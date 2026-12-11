package com.krejto.server.service;

import com.krejto.server.exceptions.*;
import com.krejto.server.model.dto.LocationDTO;
import com.krejto.server.model.dto.ServiceDTO;
import com.krejto.server.model.dto.TypeOfServiceDTO;
import com.krejto.server.model.dto.UserDTO;
import com.krejto.server.model.entity.*;
import com.krejto.server.repository.LocationRepository;
import com.krejto.server.repository.ServiceRepository;
import com.krejto.server.repository.TypeOfServiceRepository;
import com.krejto.server.repository.UserRepository;
import jakarta.transaction.Transactional;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.web.multipart.MultipartFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.Principal;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

@org.springframework.stereotype.Service
public class ServiceService {
    private static final Logger log = LoggerFactory.getLogger(ServiceService.class);
    private static final int MAX_IMAGES_PER_SERVICE = 3;
    private static final long MAX_IMAGE_SIZE_BYTES = 5L * 1024 * 1024;
    private static final long MAX_IMAGE_PIXELS = 25_000_000L;

    private final ServiceRepository serviceRepository;
    private final UserRepository userRepository;
    private final LocationRepository locationRepository;
    private final TypeOfServiceRepository typeOfServiceRepository;
    private final ServiceFilter serviceFilter;
    private final S3Client s3Client;
    private final ImageUploadRateLimiter imageUploadRateLimiter;

    @Value("${cloudflare.r2.bucket-name}")
    private String bucketName;

    @Value("${cloudflare.r2.public-url}")
    private String publicUrl;

    public ServiceService(ServiceRepository serviceRepository, UserRepository userRepository, LocationRepository locationRepository, TypeOfServiceRepository typeOfServiceRepository, ServiceFilter serviceFilter, S3Client s3Client, ImageUploadRateLimiter imageUploadRateLimiter) {
        this.serviceRepository = serviceRepository;
        this.userRepository = userRepository;
        this.locationRepository = locationRepository;
        this.typeOfServiceRepository = typeOfServiceRepository;
        this.serviceFilter = serviceFilter;
        this.s3Client = s3Client;
        this.imageUploadRateLimiter = imageUploadRateLimiter;
    }

    public Page<ServiceDTO.GetServiceResponse> getServicesByQuery(ServiceDTO.GetServiceRequest getServiceRequest) {
        Page<Service> services = serviceFilter.findByFilter(getServiceRequest.description(), getServiceRequest.typeOfService(), getServiceRequest.location(), getServiceRequest.priceStart(), getServiceRequest.priceEnd(), getServiceRequest.page(), getServiceRequest.size(), getServiceRequest.sort());

        return services.map(this::getGetServiceResponse);
    }

    public List<ServiceDTO.GetServiceResponse> getServicesByUser(Principal principal) {
        User user = userRepository.findByEmail(principal.getName()).orElseThrow(UserNotFound::new);
        List<Service> services = serviceRepository.findByUserId(user.getId());

        List<ServiceDTO.GetServiceResponse> getServiceResponseList = new ArrayList<>();

        services.forEach(service -> getServiceResponseList.add(getGetServiceResponse(service)));

        return getServiceResponseList;
    }

    public ServiceDTO.CreateServiceResponse createService(ServiceDTO.CreateServiceRequest createServiceRequest, Principal principal) {
        User user = userRepository.findByEmail(principal.getName()).orElseThrow(() -> new UserNotFound(principal.getName()));

        List<Service> userServices = serviceRepository.findByUserId(user.getId());

        userServices.forEach(service -> {
            if (service.getTypeOfService().getId().equals(createServiceRequest.typeOfServiceId())) {
                throw new UserServiceExists("User already offers this service");
            }
        });

        List<Location> locations = new ArrayList<>();
        createServiceRequest.locationsIds().forEach(locationId -> {
            Location location = locationRepository.findById(locationId).orElseThrow(() -> new LocationsOrTypesNonExistent("Location not found"));
            locations.add(location);
        });

        TypeOfService typeOfService = typeOfServiceRepository.findById(createServiceRequest.typeOfServiceId())
                .orElseThrow(() -> new LocationsOrTypesNonExistent("Type not found"));

        List<MultipartFile> files = validateFiles(createServiceRequest.files(), true);
        if (!imageUploadRateLimiter.checkAndRecord(user.getId())) {
            throw new ImageUploadRateLimitExceeded();
        }
        List<String> urls = uploadAll(files);

        try {
            Service service = new Service(user, locations, typeOfService, createServiceRequest.description(),
                    createServiceRequest.price(), createServiceRequest.address(), urls);
            serviceRepository.save(service);

            List<UUID> locationIds = locations.stream().map(Location::getId).toList();
            return new ServiceDTO.CreateServiceResponse(service.getId(), user.getId(), locationIds,
                    typeOfService.getId(), service.getDescription(), service.getPrice(), service.getAddress(), service.getUrls(), service.getServiceReviews());
        } catch (RuntimeException e) {
            deleteFiles(urls);
            throw e;
        }
    }

    @Transactional
    public ServiceDTO.UpdateServiceResponse updateService(UUID id, ServiceDTO.UpdateServiceRequest updateServiceRequest, Principal principal) {
        Service service = serviceRepository.findById(id).orElseThrow(() -> new ServiceNotFound("Service does not exist"));

        User user = userRepository.findByEmail(principal.getName()).orElseThrow(() -> new UserNotFound(principal.getName()));

        if (!service.getUser().getId().equals(user.getId()) && !user.getRole().equals("ADMIN")) {
            throw new ServiceNotFound("User does not own this service");
        }

        List<Location> locations = updateServiceRequest.locationsIds().stream()
                .map(lid -> locationRepository.findById(lid)
                        .orElseThrow(() -> new LocationsOrTypesNonExistent("Location not found")))
                .toList();
        TypeOfService type = typeOfServiceRepository.findById(updateServiceRequest.typeOfServiceId())
                .orElseThrow(() -> new LocationsOrTypesNonExistent("Type not found"));

        List<MultipartFile> files = updateServiceRequest.files();
        boolean replaceImages = files != null && !files.isEmpty();
        List<String> oldUrls = new ArrayList<>(service.getUrls());

        if (replaceImages) {
            files = validateFiles(files, false);
            if (!imageUploadRateLimiter.checkAndRecord(user.getId())) {
                throw new ImageUploadRateLimitExceeded();
            }
            List<String> newUrls = uploadAll(files);
            service.setUrls(newUrls);
        }

        service.setLocations(new ArrayList<>(locations));
        service.setTypeOfService(type);
        service.setDescription(updateServiceRequest.description());
        service.setPrice(updateServiceRequest.price());
        service.setAddress(updateServiceRequest.address());

        if (replaceImages) deleteFiles(oldUrls);

        return new ServiceDTO.UpdateServiceResponse(service.getId(), user.getId(),
                locations.stream().map(Location::getId).toList(),
                type.getId(), service.getDescription(), service.getPrice(), service.getAddress(), service.getUrls(), service.getServiceReviews());
    }

    public void deleteService(UUID id, Principal principal) {
        Service service = serviceRepository.findById(id).orElseThrow(() -> new ServiceNotFound("Service does not exist"));

        User user = userRepository.findByEmail(principal.getName()).orElseThrow(() -> new UserNotFound(principal.getName()));

        if (!service.getUser().getId().equals(user.getId()) && !user.getRole().equals("ADMIN")) {
            throw new ServiceNotFound("User does not own this service");
        }

        List<String> urls = new ArrayList<>(service.getUrls());
        serviceRepository.deleteById(id);
        deleteFiles(urls);
    }

    private ServiceDTO.@NonNull GetServiceResponse getGetServiceResponse(Service service) {
        User user = service.getUser();
        List<Location> locations = service.getLocations();
        TypeOfService typeOfService = service.getTypeOfService();
        UserDTO.GetUserResponse getUserResponse = new UserDTO.GetUserResponse(user.getId(), user.getFullName(), user.getEmail(), user.getPhoneNumber(), user.getCreatedAt());
        List<LocationDTO.GetLocationResponse> getLocationResponseList = new ArrayList<>();
        locations.forEach(location -> {
            LocationDTO.GetLocationResponse getLocationResponse = new LocationDTO.GetLocationResponse(location.getId(), location.getLocation());
            getLocationResponseList.add(getLocationResponse);
        });

        TypeOfServiceDTO.GetTypeOfServiceResponse getTypeOfServiceResponse = new TypeOfServiceDTO.GetTypeOfServiceResponse(typeOfService.getId(), typeOfService.getServiceName(), typeOfService.getServiceDescription());
        return new ServiceDTO.GetServiceResponse(service.getId(), getUserResponse, getLocationResponseList, getTypeOfServiceResponse, service.getDescription(), service.getPrice(), service.getAddress(), service.getUrls(), service.getServiceReviews());
    }

    private List<String> uploadAll(List<MultipartFile> files) {
        List<MultipartFile> list = validateFiles(files, true);
        List<String> urls = new ArrayList<>();
        try {
            for (MultipartFile f : list) urls.add(uploadFile(f));
            return urls;
        } catch (Exception e) {
            deleteFiles(urls);
            throw e instanceof RuntimeException re ? re : new RuntimeException(e);
        }
    }

    private List<MultipartFile> validateFiles(List<MultipartFile> files, boolean requireAtLeastOne) {
        List<MultipartFile> list = files == null ? List.of() : files;
        if (list.size() > MAX_IMAGES_PER_SERVICE) throw new InvalidImages("Max 3 images");
        if (requireAtLeastOne && list.isEmpty()) throw new InvalidImages("At least one image is required");
        return list;
    }

    private void deleteFiles(List<String> urls) {
        for (String url : urls) {
            try { deleteFile(url); } catch (Exception ignored) {
                log.warn("Failed to delete service image {}", url, ignored);
            }
        }
    }

    private String uploadFile(MultipartFile file) throws IOException {
        if (file.isEmpty()) throw new InvalidImages("Image file is empty");
        if (file.getSize() > MAX_IMAGE_SIZE_BYTES) throw new InvalidImages("Max 5MB");

        byte[] bytes = file.getBytes();
        String format = validateImage(bytes);
        boolean png = "png".equals(format);
        String ext = png ? ".png" : ".jpg";
        String contentType = png ? "image/png" : "image/jpeg";
        String key = "services/" + UUID.randomUUID() + ext;

        s3Client.putObject(PutObjectRequest.builder()
                        .bucket(bucketName).key(key)
                        .contentType(contentType)
                        .cacheControl("public, max-age=31536000")
                        .build(),
                RequestBody.fromBytes(bytes));

        return publicUrlBase() + "/" + key;
    }

    private void deleteFile(String url) {
        String prefix = publicUrlBase() + "/";
        if (!url.startsWith(prefix)) {
            throw new IllegalArgumentException("Image URL does not belong to the configured public URL");
        }
        String key = url.substring(prefix.length());
        s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucketName).key(key).build());
    }

    private String publicUrlBase() {
        return publicUrl.replaceAll("/+$", "");
    }

    private String validateImage(byte[] bytes) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (input == null) throw new InvalidImages("Not a valid image");
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new InvalidImages("Not a valid image");

            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                String format = reader.getFormatName().toLowerCase();
                if (!format.equals("png") && !format.equals("jpeg")) {
                    throw new InvalidImages("Only PNG and JPEG images are supported");
                }
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels > MAX_IMAGE_PIXELS) throw new InvalidImages("Image dimensions are too large");
                if (reader.read(0) == null) throw new InvalidImages("Not a valid image");
                return format;
            } finally {
                reader.dispose();
            }
        }
    }
}
