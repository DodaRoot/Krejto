package com.krejto.server;

import com.krejto.server.exceptions.InvalidImages;
import com.krejto.server.exceptions.ImageUploadRateLimitExceeded;
import com.krejto.server.exceptions.LocationsOrTypesNonExistent;
import com.krejto.server.exceptions.ServiceNotFound;
import com.krejto.server.exceptions.UserNotFound;
import com.krejto.server.exceptions.UserServiceExists;
import com.krejto.server.model.dto.ServiceDTO;
import com.krejto.server.model.entity.Location;
import com.krejto.server.model.entity.Role;
import com.krejto.server.model.entity.Service;
import com.krejto.server.model.entity.TypeOfService;
import com.krejto.server.model.entity.User;
import com.krejto.server.repository.LocationRepository;
import com.krejto.server.repository.ServiceRepository;
import com.krejto.server.repository.TypeOfServiceRepository;
import com.krejto.server.repository.UserRepository;
import com.krejto.server.service.ServiceFilter;
import com.krejto.server.service.ImageUploadRateLimiter;
import com.krejto.server.service.ServiceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ServiceServiceTests {
    private static final String BUCKET = "test-bucket";
    private static final String PUBLIC_URL = "https://images.example.com";

    @Mock
    private ServiceRepository serviceRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private LocationRepository locationRepository;
    @Mock
    private TypeOfServiceRepository typeOfServiceRepository;
    @Mock
    private ServiceFilter serviceFilter;
    @Mock
    private S3Client s3Client;
    @Mock
    private ImageUploadRateLimiter imageUploadRateLimiter;
    @InjectMocks
    private ServiceService serviceService;

    @BeforeEach
    void setUp() {
        // @Value fields are not filled in unit tests, so set them by hand
        ReflectionTestUtils.setField(serviceService, "bucketName", BUCKET);
        ReflectionTestUtils.setField(serviceService, "publicUrl", PUBLIC_URL);
        lenient().when(imageUploadRateLimiter.checkAndRecord(any())).thenReturn(true);
    }

    // ================= create =================

    @Test
    void createServiceSavesServiceWithResolvedUserLocationAndType() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID locationId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();
        User user = user("taylor@example.com", userId, "USER");
        Location location = new Location("Central");
        ReflectionTestUtils.setField(location, "id", locationId);
        TypeOfService type = type(typeId);
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(serviceRepository.findByUserId(userId)).thenReturn(List.of());
        when(locationRepository.findById(locationId)).thenReturn(Optional.of(location));
        when(typeOfServiceRepository.findById(typeId)).thenReturn(Optional.of(type));

        ServiceDTO.CreateServiceResponse response = serviceService.createService(
                createRequest(List.of(locationId), typeId, "Fix leaking pipe", new BigDecimal("125.00"), "1 Main St", List.of(png("photo.png"))),
                () -> user.getEmail());

        ArgumentCaptor<Service> serviceCaptor = ArgumentCaptor.forClass(Service.class);
        verify(serviceRepository).save(serviceCaptor.capture());
        Service savedService = serviceCaptor.getValue();
        assertAll(
                () -> assertSame(user, savedService.getUser()),
                () -> assertEquals(List.of(location), savedService.getLocations()),
                () -> assertSame(type, savedService.getTypeOfService()),
                () -> assertEquals("Fix leaking pipe", savedService.getDescription()),
                () -> assertEquals(new BigDecimal("125.00"), savedService.getPrice()),
                () -> assertEquals("1 Main St", savedService.getAddress()),
                () -> assertEquals(1, savedService.getUrls().size()),
                () -> assertEquals(userId, response.userId()),
                () -> assertEquals(List.of(locationId), response.locationsIds()),
                () -> assertEquals(typeId, response.typeOfServiceId())
        );
        verify(imageUploadRateLimiter).checkAndRecord(userId);
        verify(s3Client).putObject(any(PutObjectRequest.class), any(RequestBody.class));
    }

    @Test
    void createServiceRejectsDuplicateTypeForSameUser() {
        UUID userId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();
        User user = user("taylor@example.com", userId, "USER");
        Service existing = new Service(user, List.of(), type(typeId), "Existing", BigDecimal.TEN, null, List.of());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(serviceRepository.findByUserId(userId)).thenReturn(List.of(existing));

        assertThrows(UserServiceExists.class, () -> serviceService.createService(
                createRequest(List.of(), typeId, "Another", BigDecimal.ONE, null, List.of()),
                () -> user.getEmail()));

        verify(serviceRepository, never()).save(any(Service.class));
        verifyNoInteractions(locationRepository, s3Client);
    }

    @Test
    void createServiceFailsWhenUserDoesNotExist() {
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        assertThrows(UserNotFound.class, () -> serviceService.createService(
                createRequest(List.of(), UUID.randomUUID(), "Service", BigDecimal.ONE, null, List.of()),
                () -> "missing@example.com"));

        verifyNoInteractions(serviceRepository, locationRepository, typeOfServiceRepository, s3Client);
    }

    @Test
    void createServiceFailsWhenTypeDoesNotExistAndUploadsNothing() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();
        User user = user("taylor@example.com", userId, "USER");
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(serviceRepository.findByUserId(userId)).thenReturn(List.of());
        when(typeOfServiceRepository.findById(typeId)).thenReturn(Optional.empty());

        assertThrows(LocationsOrTypesNonExistent.class, () -> serviceService.createService(
                createRequest(List.of(), typeId, "Fix pipe", BigDecimal.TEN, null, List.of(png("one.png"))),
                () -> user.getEmail()));

        verifyNoInteractions(s3Client);
        verify(serviceRepository, never()).save(any(Service.class));
    }

    // ================= create: images =================

    @Test
    void createServiceUploadsEachImageToR2AndSavesTheLinks() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();
        User user = user("taylor@example.com", userId, "USER");
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(serviceRepository.findByUserId(userId)).thenReturn(List.of());
        when(typeOfServiceRepository.findById(typeId)).thenReturn(Optional.of(type(typeId)));

        serviceService.createService(
                createRequest(List.of(), typeId, "Fix pipe", BigDecimal.TEN, null,
                        List.of(png("one.png"), png("two.png"))),
                () -> user.getEmail());

        ArgumentCaptor<PutObjectRequest> putCaptor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client, times(2)).putObject(putCaptor.capture(), any(RequestBody.class));
        putCaptor.getAllValues().forEach(put -> assertAll(
                () -> assertEquals(BUCKET, put.bucket()),
                () -> assertTrue(put.key().startsWith("services/")),
                () -> assertTrue(put.key().endsWith(".png")),
                () -> assertEquals("image/png", put.contentType())
        ));
        assertNotEquals(putCaptor.getAllValues().get(0).key(), putCaptor.getAllValues().get(1).key());

        // the links saved in Postgres are public url + key
        ArgumentCaptor<Service> serviceCaptor = ArgumentCaptor.forClass(Service.class);
        verify(serviceRepository).save(serviceCaptor.capture());
        List<String> urls = serviceCaptor.getValue().getUrls();
        assertEquals(2, urls.size());
        urls.forEach(url -> assertTrue(url.startsWith(PUBLIC_URL + "/services/")));
    }

    @Test
    void createServiceRejectsNullFiles() {
        UUID userId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();
        User user = user("taylor@example.com", userId, "USER");
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(serviceRepository.findByUserId(userId)).thenReturn(List.of());
        when(typeOfServiceRepository.findById(typeId)).thenReturn(Optional.of(type(typeId)));

        assertThrows(InvalidImages.class, () -> serviceService.createService(
                createRequest(List.of(), typeId, "Fix pipe", BigDecimal.TEN, null, null),
                () -> user.getEmail()));

        verifyNoInteractions(s3Client);
        verifyNoInteractions(imageUploadRateLimiter);
        verify(serviceRepository, never()).save(any(Service.class));
    }

    @Test
    void createServiceIgnoresContentTypeSentByClient() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();
        User user = user("taylor@example.com", userId, "USER");
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(serviceRepository.findByUserId(userId)).thenReturn(List.of());
        when(typeOfServiceRepository.findById(typeId)).thenReturn(Optional.of(type(typeId)));

        // PNG bytes are detected from their contents rather than the client-supplied type.
        MultipartFile sneaky = new MockMultipartFile("files", "x.html", "text/html", pngBytes());

        serviceService.createService(
                createRequest(List.of(), typeId, "Fix pipe", BigDecimal.TEN, null, List.of(sneaky)),
                () -> user.getEmail());

        ArgumentCaptor<PutObjectRequest> putCaptor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client).putObject(putCaptor.capture(), any(RequestBody.class));
        assertEquals("image/png", putCaptor.getValue().contentType());
        assertTrue(putCaptor.getValue().key().endsWith(".png"));
    }

    @Test
    void createServiceRejectsMoreThanThreeImages() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();
        User user = user("taylor@example.com", userId, "USER");
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(serviceRepository.findByUserId(userId)).thenReturn(List.of());
        when(typeOfServiceRepository.findById(typeId)).thenReturn(Optional.of(type(typeId)));

        List<MultipartFile> files = List.of(png("1.png"), png("2.png"), png("3.png"), png("4.png"));

        assertThrows(InvalidImages.class, () -> serviceService.createService(
                createRequest(List.of(), typeId, "Fix pipe", BigDecimal.TEN, null, files),
                () -> user.getEmail()));

        verifyNoInteractions(s3Client);
        verify(serviceRepository, never()).save(any(Service.class));
    }

    @Test
    void createServiceRejectsUploadWhenUserExceedsRateLimit() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();
        User user = user("taylor@example.com", userId, "USER");
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(serviceRepository.findByUserId(userId)).thenReturn(List.of());
        when(typeOfServiceRepository.findById(typeId)).thenReturn(Optional.of(type(typeId)));
        when(imageUploadRateLimiter.checkAndRecord(userId)).thenReturn(false);

        assertThrows(ImageUploadRateLimitExceeded.class, () -> serviceService.createService(
                createRequest(List.of(), typeId, "Fix pipe", BigDecimal.TEN, null, List.of(png("one.png"))),
                () -> user.getEmail()));

        verifyNoInteractions(s3Client);
        verify(serviceRepository, never()).save(any(Service.class));
    }

    @Test
    void createServiceRejectsFileThatIsNotAnImage() {
        UUID userId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();
        User user = user("taylor@example.com", userId, "USER");
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(serviceRepository.findByUserId(userId)).thenReturn(List.of());
        when(typeOfServiceRepository.findById(typeId)).thenReturn(Optional.of(type(typeId)));

        // pretends to be a PNG, but the bytes are just text
        MultipartFile fake = new MockMultipartFile("files", "fake.png", "image/png", "not an image".getBytes());

        assertThrows(InvalidImages.class, () -> serviceService.createService(
                createRequest(List.of(), typeId, "Fix pipe", BigDecimal.TEN, null, List.of(fake)),
                () -> user.getEmail()));

        verifyNoInteractions(s3Client);
        verify(serviceRepository, never()).save(any(Service.class));
    }

    @Test
    void createServiceRejectsImageOverFiveMegabytes() {
        UUID userId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();
        User user = user("taylor@example.com", userId, "USER");
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(serviceRepository.findByUserId(userId)).thenReturn(List.of());
        when(typeOfServiceRepository.findById(typeId)).thenReturn(Optional.of(type(typeId)));

        MultipartFile big = new MockMultipartFile("files", "big.png", "image/png", new byte[5 * 1024 * 1024 + 1]);

        assertThrows(InvalidImages.class, () -> serviceService.createService(
                createRequest(List.of(), typeId, "Fix pipe", BigDecimal.TEN, null, List.of(big)),
                () -> user.getEmail()));

        verifyNoInteractions(s3Client);
        verify(serviceRepository, never()).save(any(Service.class));
    }

    @Test
    void createServiceRemovesUploadedFilesWhenSaveFails() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();
        User user = user("taylor@example.com", userId, "USER");
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(serviceRepository.findByUserId(userId)).thenReturn(List.of());
        when(typeOfServiceRepository.findById(typeId)).thenReturn(Optional.of(type(typeId)));
        when(serviceRepository.save(any(Service.class))).thenThrow(new RuntimeException("db down"));

        assertThrows(RuntimeException.class, () -> serviceService.createService(
                createRequest(List.of(), typeId, "Fix pipe", BigDecimal.TEN, null, List.of(png("one.png"))),
                () -> user.getEmail()));

        verify(s3Client).putObject(any(PutObjectRequest.class), any(RequestBody.class));
        ArgumentCaptor<DeleteObjectRequest> deleteCaptor = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(s3Client).deleteObject(deleteCaptor.capture());
        assertEquals(BUCKET, deleteCaptor.getValue().bucket());
        assertTrue(deleteCaptor.getValue().key().startsWith("services/"));
    }

    // ================= update =================

    @Test
    void updateServiceRejectsUserWhoDoesNotOwnService() {
        UUID serviceId = UUID.randomUUID();
        User owner = user("owner@example.com", UUID.randomUUID(), "USER");
        User otherUser = user("other@example.com", UUID.randomUUID(), "USER");
        Service existing = new Service(owner, List.of(), type(UUID.randomUUID()),
                "Existing", BigDecimal.TEN, null, List.of());
        when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(existing));
        when(userRepository.findByEmail(otherUser.getEmail())).thenReturn(Optional.of(otherUser));

        assertThrows(ServiceNotFound.class, () -> serviceService.updateService(
                serviceId,
                updateRequest(List.of(), UUID.randomUUID(), "Updated", BigDecimal.ONE, null, null),
                () -> otherUser.getEmail()));

        verifyNoInteractions(locationRepository, typeOfServiceRepository, s3Client);
    }

    @Test
    void updateServiceWithoutFilesKeepsOldImages() {
        UUID serviceId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();
        User owner = user("owner@example.com", UUID.randomUUID(), "USER");
        String oldUrl = PUBLIC_URL + "/services/old.jpg";
        Service existing = new Service(owner, List.of(), type(typeId),
                "Existing", BigDecimal.TEN, null, new ArrayList<>(List.of(oldUrl)));
        when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(existing));
        when(userRepository.findByEmail(owner.getEmail())).thenReturn(Optional.of(owner));
        when(typeOfServiceRepository.findById(typeId)).thenReturn(Optional.of(type(typeId)));

        serviceService.updateService(serviceId,
                updateRequest(List.of(), typeId, "New description", new BigDecimal("99.00"), "2 Side St", null),
                () -> owner.getEmail());

        assertAll(
                () -> assertEquals("New description", existing.getDescription()),
                () -> assertEquals(new BigDecimal("99.00"), existing.getPrice()),
                () -> assertEquals("2 Side St", existing.getAddress()),
                () -> assertEquals(List.of(oldUrl), existing.getUrls())
        );
        verifyNoInteractions(s3Client);
    }

    @Test
    void updateServiceRejectsMoreThanThreeImagesBeforeRateLimitOrR2() throws IOException {
        UUID serviceId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();
        User owner = user("owner@example.com", UUID.randomUUID(), "USER");
        Service existing = new Service(owner, List.of(), type(typeId),
                "Existing", BigDecimal.TEN, null, new ArrayList<>());
        when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(existing));
        when(userRepository.findByEmail(owner.getEmail())).thenReturn(Optional.of(owner));
        when(typeOfServiceRepository.findById(typeId)).thenReturn(Optional.of(type(typeId)));
        List<MultipartFile> files = List.of(
                png("one.png"), png("two.png"), png("three.png"), png("four.png"));

        assertThrows(InvalidImages.class, () -> serviceService.updateService(
                serviceId,
                updateRequest(List.of(), typeId, "Existing", BigDecimal.TEN, null, files),
                () -> owner.getEmail()));

        verifyNoInteractions(imageUploadRateLimiter, s3Client);
        assertTrue(existing.getUrls().isEmpty());
    }

    @Test
    void updateServiceWithNewFilesUploadsFirstThenDeletesOldImages() throws Exception {
        UUID serviceId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();
        User owner = user("owner@example.com", UUID.randomUUID(), "USER");
        String oldUrl = PUBLIC_URL + "/services/old.jpg";
        Service existing = new Service(owner, List.of(), type(typeId),
                "Existing", BigDecimal.TEN, null, new ArrayList<>(List.of(oldUrl)));
        when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(existing));
        when(userRepository.findByEmail(owner.getEmail())).thenReturn(Optional.of(owner));
        when(typeOfServiceRepository.findById(typeId)).thenReturn(Optional.of(type(typeId)));

        serviceService.updateService(serviceId,
                updateRequest(List.of(), typeId, "Existing", BigDecimal.TEN, null, List.of(png("new.png"))),
                () -> owner.getEmail());

        // new image first, old image removed after
        InOrder inOrder = inOrder(s3Client);
        inOrder.verify(s3Client).putObject(any(PutObjectRequest.class), any(RequestBody.class));
        ArgumentCaptor<DeleteObjectRequest> deleteCaptor = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        inOrder.verify(s3Client).deleteObject(deleteCaptor.capture());
        assertEquals("services/old.jpg", deleteCaptor.getValue().key());

        assertEquals(1, existing.getUrls().size());
        assertNotEquals(oldUrl, existing.getUrls().get(0));
        assertTrue(existing.getUrls().get(0).startsWith(PUBLIC_URL + "/services/"));
    }

    @Test
    void updateServiceKeepsOldImagesWhenNewUploadFails() {
        UUID serviceId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();
        User owner = user("owner@example.com", UUID.randomUUID(), "USER");
        String oldUrl = PUBLIC_URL + "/services/old.jpg";
        Service existing = new Service(owner, List.of(), type(typeId),
                "Existing", BigDecimal.TEN, null, new ArrayList<>(List.of(oldUrl)));
        when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(existing));
        when(userRepository.findByEmail(owner.getEmail())).thenReturn(Optional.of(owner));
        when(typeOfServiceRepository.findById(typeId)).thenReturn(Optional.of(type(typeId)));

        MultipartFile fake = new MockMultipartFile("files", "fake.png", "image/png", "not an image".getBytes());

        assertThrows(InvalidImages.class, () -> serviceService.updateService(serviceId,
                updateRequest(List.of(), typeId, "Changed", BigDecimal.ONE, null, List.of(fake)),
                () -> owner.getEmail()));

        assertEquals(List.of(oldUrl), existing.getUrls());
        verifyNoInteractions(s3Client);
    }

    // ================= delete =================

    @Test
    void deleteServiceDeletesServiceOwnedByCallerAndItsImages() {
        UUID serviceId = UUID.randomUUID();
        User owner = user("owner@example.com", UUID.randomUUID(), "USER");
        Service ownedService = new Service(owner, List.of(), type(UUID.randomUUID()),
                "Existing", BigDecimal.TEN, null,
                new ArrayList<>(List.of(PUBLIC_URL + "/services/a.jpg", PUBLIC_URL + "/services/b.png")));
        when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(ownedService));
        when(userRepository.findByEmail(owner.getEmail())).thenReturn(Optional.of(owner));

        serviceService.deleteService(serviceId, () -> owner.getEmail());

        verify(serviceRepository).deleteById(serviceId);
        ArgumentCaptor<DeleteObjectRequest> deleteCaptor = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(s3Client, times(2)).deleteObject(deleteCaptor.capture());
        assertEquals(List.of("services/a.jpg", "services/b.png"),
                deleteCaptor.getAllValues().stream().map(DeleteObjectRequest::key).toList());
        deleteCaptor.getAllValues().forEach(d -> assertEquals(BUCKET, d.bucket()));
    }

    @Test
    void deleteServiceStillSucceedsWhenR2DeleteFails() {
        UUID serviceId = UUID.randomUUID();
        User owner = user("owner@example.com", UUID.randomUUID(), "USER");
        Service ownedService = new Service(owner, List.of(), type(UUID.randomUUID()),
                "Existing", BigDecimal.TEN, null,
                new ArrayList<>(List.of(PUBLIC_URL + "/services/a.jpg", PUBLIC_URL + "/services/b.jpg")));
        when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(ownedService));
        when(userRepository.findByEmail(owner.getEmail())).thenReturn(Optional.of(owner));
        when(s3Client.deleteObject(any(DeleteObjectRequest.class))).thenThrow(new RuntimeException("r2 down"));

        assertDoesNotThrow(() -> serviceService.deleteService(serviceId, () -> owner.getEmail()));

        verify(serviceRepository).deleteById(serviceId);
        // it tried both files even though the first one failed
        verify(s3Client, times(2)).deleteObject(any(DeleteObjectRequest.class));
    }

    @Test
    void deleteServiceRejectsNonOwner() {
        UUID serviceId = UUID.randomUUID();
        User owner = user("owner@example.com", UUID.randomUUID(), "USER");
        User otherUser = user("other@example.com", UUID.randomUUID(), "USER");
        Service ownedService = new Service(owner, List.of(), type(UUID.randomUUID()),
                "Existing", BigDecimal.TEN, null, new ArrayList<>(List.of(PUBLIC_URL + "/services/a.jpg")));
        when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(ownedService));
        when(userRepository.findByEmail(otherUser.getEmail())).thenReturn(Optional.of(otherUser));

        assertThrows(ServiceNotFound.class,
                () -> serviceService.deleteService(serviceId, () -> otherUser.getEmail()));

        verify(serviceRepository, never()).deleteById(any());
        verifyNoInteractions(s3Client);
    }

    // ================= helpers =================

    // Your records take (locations, type, description, price, files, address)
    private static ServiceDTO.CreateServiceRequest createRequest(List<UUID> locationIds, UUID typeId, String description,
                                                                 BigDecimal price, String address, List<MultipartFile> files) {
        return new ServiceDTO.CreateServiceRequest(locationIds, typeId, description, price, files, address);
    }

    // Assumes UpdateServiceRequest uses the same order as CreateServiceRequest; change here if not
    private static ServiceDTO.UpdateServiceRequest updateRequest(List<UUID> locationIds, UUID typeId, String description,
                                                                 BigDecimal price, String address, List<MultipartFile> files) {
        return new ServiceDTO.UpdateServiceRequest(locationIds, typeId, description, price, files, address);
    }

    private static TypeOfService type(UUID id) {
        TypeOfService type = new TypeOfService("Plumbing", "Pipe repairs");
        ReflectionTestUtils.setField(type, "id", id);
        return type;
    }

    // A real, tiny PNG so ImageIO.read() accepts it
    private static byte[] pngBytes() throws IOException {
        BufferedImage img = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private static MockMultipartFile png(String name) throws IOException {
        return new MockMultipartFile("files", name, "image/png", pngBytes());
    }

    private static User user(String email, UUID id, String roleName) {
        User user = new User("Taylor Doe", email, "hash", "555-0100", new Role(roleName));
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}