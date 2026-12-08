package com.krejto.server;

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
import com.krejto.server.service.ServiceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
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
    @InjectMocks
    private ServiceService serviceService;

    @BeforeEach
    void setUp() {
        // @Value fields are not filled in unit tests, so set them by hand
        ReflectionTestUtils.setField(serviceService, "bucketName", BUCKET);
        ReflectionTestUtils.setField(serviceService, "publicUrl", PUBLIC_URL);
    }

    // ---------- existing tests (now with a files argument) ----------

    @Test
    void createServiceSavesServiceWithResolvedUserLocationAndType() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID locationId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();
        User user = user("taylor@example.com", userId, "USER");
        Location location = new Location("Central");
        ReflectionTestUtils.setField(location, "id", locationId);
        TypeOfService type = new TypeOfService("Plumbing", "Pipe repairs");
        ReflectionTestUtils.setField(type, "id", typeId);
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(serviceRepository.findByUserId(userId)).thenReturn(List.of());
        when(locationRepository.findById(locationId)).thenReturn(Optional.of(location));
        when(typeOfServiceRepository.findById(typeId)).thenReturn(Optional.of(type));
        ServiceDTO.CreateServiceRequest request = request(List.of(locationId), typeId, "Fix leaking pipe",
                new BigDecimal("125.00"), "1 Main St", List.of());

        ServiceDTO.CreateServiceResponse response =
                serviceService.createService(request, () -> user.getEmail());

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
                () -> assertEquals(userId, response.userId()),
                () -> assertEquals(List.of(locationId), response.locationsIds()),
                () -> assertEquals(typeId, response.typeOfServiceId())
        );
        verifyNoInteractions(s3Client);
    }

    @Test
    void createServiceRejectsDuplicateTypeForSameUser() {
        UUID userId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();
        User user = user("taylor@example.com", userId, "USER");
        TypeOfService type = new TypeOfService("Plumbing", "Pipe repairs");
        ReflectionTestUtils.setField(type, "id", typeId);
        Service existing = new Service(user, List.of(), type, "Existing", BigDecimal.TEN, null);
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(serviceRepository.findByUserId(userId)).thenReturn(List.of(existing));
        ServiceDTO.CreateServiceRequest request = request(List.of(), typeId, "Another", BigDecimal.ONE, null, List.of());

        assertThrows(UserServiceExists.class,
                () -> serviceService.createService(request, () -> user.getEmail()));

        verify(serviceRepository, never()).save(any(Service.class));
        verifyNoInteractions(locationRepository, s3Client);
    }

    @Test
    void createServiceFailsWhenUserDoesNotExist() {
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        assertThrows(UserNotFound.class, () -> serviceService.createService(
                request(List.of(), UUID.randomUUID(), "Service", BigDecimal.ONE, null, List.of()),
                () -> "missing@example.com"));

        verifyNoInteractions(serviceRepository, locationRepository, typeOfServiceRepository, s3Client);
    }

    @Test
    void updateServiceRejectsUserWhoDoesNotOwnService() {
        UUID serviceId = UUID.randomUUID();
        User owner = user("owner@example.com", UUID.randomUUID(), "USER");
        User otherUser = user("other@example.com", UUID.randomUUID(), "USER");
        Service existing = new Service(owner, List.of(), new TypeOfService("Plumbing", "Repairs"),
                "Existing", BigDecimal.TEN, null);
        when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(existing));
        when(userRepository.findByEmail(otherUser.getEmail())).thenReturn(Optional.of(otherUser));

        assertThrows(ServiceNotFound.class, () -> serviceService.updateService(
                serviceId,
                new ServiceDTO.UpdateServiceRequest(List.of(), UUID.randomUUID(), "Updated", BigDecimal.ONE, null),
                () -> otherUser.getEmail()));

        verifyNoInteractions(locationRepository, typeOfServiceRepository);
    }

    @Test
    void deleteServiceDeletesServiceOwnedByCaller() {
        UUID serviceId = UUID.randomUUID();
        User owner = user("owner@example.com", UUID.randomUUID(), "USER");
        Service ownedService = new Service(owner, List.of(), new TypeOfService("Plumbing", "Repairs"),
                "Existing", BigDecimal.TEN, null);
        when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(ownedService));
        when(userRepository.findByEmail(owner.getEmail())).thenReturn(Optional.of(owner));

        serviceService.deleteService(serviceId, () -> owner.getEmail());

        verify(serviceRepository).deleteById(serviceId);
    }

    @Test
    void deleteServiceRejectsNonOwner() {
        UUID serviceId = UUID.randomUUID();
        User owner = user("owner@example.com", UUID.randomUUID(), "USER");
        User otherUser = user("other@example.com", UUID.randomUUID(), "USER");
        Service ownedService = new Service(owner, List.of(), new TypeOfService("Plumbing", "Repairs"),
                "Existing", BigDecimal.TEN, null);
        when(serviceRepository.findById(serviceId)).thenReturn(Optional.of(ownedService));
        when(userRepository.findByEmail(otherUser.getEmail())).thenReturn(Optional.of(otherUser));

        assertThrows(ServiceNotFound.class,
                () -> serviceService.deleteService(serviceId, () -> otherUser.getEmail()));

        verify(serviceRepository, never()).deleteById(any());
    }

    // ---------- new image tests ----------

    @Test
    void createServiceUploadsEachImageToR2() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();
        User user = user("taylor@example.com", userId, "USER");
        TypeOfService type = new TypeOfService("Plumbing", "Pipe repairs");
        ReflectionTestUtils.setField(type, "id", typeId);
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(serviceRepository.findByUserId(userId)).thenReturn(List.of());
        when(typeOfServiceRepository.findById(typeId)).thenReturn(Optional.of(type));

        List<MultipartFile> files = List.of(png("one.png"), png("two.png"));

        serviceService.createService(
                request(List.of(), typeId, "Fix pipe", BigDecimal.TEN, null, files),
                () -> user.getEmail());

        ArgumentCaptor<PutObjectRequest> putCaptor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client, times(2)).putObject(putCaptor.capture(), any(RequestBody.class));
        putCaptor.getAllValues().forEach(put -> assertAll(
                () -> assertEquals(BUCKET, put.bucket()),
                () -> assertTrue(put.key().startsWith("services/")),
                () -> assertTrue(put.key().endsWith(".png")),
                () -> assertEquals("image/png", put.contentType())
        ));
        // every image gets its own unique key
        assertNotEquals(putCaptor.getAllValues().get(0).key(), putCaptor.getAllValues().get(1).key());
        verify(serviceRepository).save(any(Service.class));
    }

    @Test
    void createServiceWithNullFilesUploadsNothing() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();
        User user = user("taylor@example.com", userId, "USER");
        TypeOfService type = new TypeOfService("Plumbing", "Pipe repairs");
        ReflectionTestUtils.setField(type, "id", typeId);
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(serviceRepository.findByUserId(userId)).thenReturn(List.of());
        when(typeOfServiceRepository.findById(typeId)).thenReturn(Optional.of(type));

        serviceService.createService(
                request(List.of(), typeId, "Fix pipe", BigDecimal.TEN, null, null),
                () -> user.getEmail());

        verifyNoInteractions(s3Client);
        verify(serviceRepository).save(any(Service.class));
    }

    @Test
    void createServiceRejectsMoreThanThreeImages() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();
        User user = user("taylor@example.com", userId, "USER");
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(serviceRepository.findByUserId(userId)).thenReturn(List.of());
        lenient().when(typeOfServiceRepository.findById(typeId))
                .thenReturn(Optional.of(new TypeOfService("Plumbing", "Pipe repairs")));

        List<MultipartFile> files = List.of(png("1.png"), png("2.png"), png("3.png"), png("4.png"));

        Exception ex = assertThrows(Exception.class, () -> serviceService.createService(
                request(List.of(), typeId, "Fix pipe", BigDecimal.TEN, null, files),
                () -> user.getEmail()));

        assertEquals("Max 3 images", ex.getMessage());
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
        lenient().when(typeOfServiceRepository.findById(typeId))
                .thenReturn(Optional.of(new TypeOfService("Plumbing", "Pipe repairs")));

        // pretends to be a PNG, but the bytes are just text
        MultipartFile fake = new MockMultipartFile("files", "fake.png", "image/png", "not an image".getBytes());

        Exception ex = assertThrows(Exception.class, () -> serviceService.createService(
                request(List.of(), typeId, "Fix pipe", BigDecimal.TEN, null, List.of(fake)),
                () -> user.getEmail()));

        assertEquals("Not a valid image", ex.getMessage());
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
        lenient().when(typeOfServiceRepository.findById(typeId))
                .thenReturn(Optional.of(new TypeOfService("Plumbing", "Pipe repairs")));

        MultipartFile big = new MockMultipartFile("files", "big.png", "image/png",
                new byte[5 * 1024 * 1024 + 1]);

        Exception ex = assertThrows(Exception.class, () -> serviceService.createService(
                request(List.of(), typeId, "Fix pipe", BigDecimal.TEN, null, List.of(big)),
                () -> user.getEmail()));

        assertEquals("Max 5MB", ex.getMessage());
        verifyNoInteractions(s3Client);
        verify(serviceRepository, never()).save(any(Service.class));
    }

    // ---------- helpers ----------

    // Change the argument order here if your CreateServiceRequest record is different
    private static ServiceDTO.CreateServiceRequest request(List<UUID> locationIds, UUID typeId, String description,
                                                           BigDecimal price, String address, List<MultipartFile> files) {
        return new ServiceDTO.CreateServiceRequest(locationIds, typeId, description, price, files, address);
    }

    // Builds a real, tiny PNG so ImageIO.read() accepts it
    private static MockMultipartFile png(String name) throws IOException {
        BufferedImage img = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return new MockMultipartFile("files", name, "image/png", out.toByteArray());
    }

    private static User user(String email, UUID id, String roleName) {
        User user = new User("Taylor Doe", email, "hash", "555-0100", new Role(roleName));
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}
