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
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@org.springframework.stereotype.Service
public class ServiceService {
    private final ServiceRepository serviceRepository;
    private final UserRepository userRepository;
    private final LocationRepository locationRepository;
    private final TypeOfServiceRepository typeOfServiceRepository;
    private final ServiceFilter serviceFilter;
    private final S3Client s3Client;

    @Value("${application.cloudflare.r2.bucket-name}")
    private String bucketName;

    @Value("${application.cloudflare.r2.public-url}")
    private String publicUrl;

    public ServiceService(ServiceRepository serviceRepository, UserRepository userRepository, LocationRepository locationRepository, TypeOfServiceRepository typeOfServiceRepository, ServiceFilter serviceFilter, S3Client s3Client) {
        this.serviceRepository = serviceRepository;
        this.userRepository = userRepository;
        this.locationRepository = locationRepository;
        this.typeOfServiceRepository = typeOfServiceRepository;
        this.serviceFilter = serviceFilter;
        this.s3Client = s3Client;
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

        TypeOfService typeOfService = typeOfServiceRepository.findById(createServiceRequest.typeOfServiceId()).orElse(null);

        List<MultipartFile> files = createServiceRequest.files() == null ? List.of() : createServiceRequest.files();
        if (files.size() > 3) throw new InvalidImages("Max 3 images");

        List<String> urls = new ArrayList<>();
        try {
            for (MultipartFile file : files) {
                String linkToFile = uploadFile(file);
                urls.add(linkToFile);
            }
        } catch (Exception e) {
            urls.forEach(this::deleteFile);
            throw e instanceof RuntimeException runtimeException ? runtimeException : new RuntimeException(e);
        }

        Service service = new Service(user, locations, typeOfService, createServiceRequest.description(),createServiceRequest.price(), createServiceRequest.address());

        serviceRepository.save(service);

        List<UUID> locationIds = new ArrayList<>();

        locations.forEach(location -> {
            UUID locationId = location.getId();
            locationIds.add(locationId);
        });

        return new ServiceDTO.CreateServiceResponse(service.getId(), service.getUser().getId(), locationIds, service.getTypeOfService().getId(), service.getDescription(), service.getPrice(), service.getAddress());
    }

    @Transactional
    public ServiceDTO.UpdateServiceResponse updateService(UUID id, ServiceDTO.UpdateServiceRequest updateServiceRequest, Principal principal) {
        Service service = serviceRepository.findById(id).orElseThrow(() -> new ServiceNotFound("Service does not exist"));

        User user = userRepository.findByEmail(principal.getName()).orElseThrow(() -> new UserNotFound(principal.getName()));

        if (!service.getUser().getId().equals(user.getId()) && !user.getRole().equals("ADMIN")) {
            throw new ServiceNotFound("User does not own this service");
        }

        List<Location> locations = new ArrayList<>();
        updateServiceRequest.locationsIds().forEach(locationId -> {
            Location location = locationRepository.findById(locationId).orElse(null);
            locations.add(location);
        });

        service.setLocations(locations);
        service.setTypeOfService(typeOfServiceRepository.findById(updateServiceRequest.typeOfServiceId()).orElse(null));
        service.setDescription(updateServiceRequest.description());
        service.setPrice(updateServiceRequest.price());
        service.setAddress(updateServiceRequest.address());

        List<UUID> locationIds = new ArrayList<>();
        locations.forEach(location -> {
            UUID locationId = location.getId();
            locationIds.add(locationId);
        });

        return new ServiceDTO.UpdateServiceResponse(service.getId(), service.getUser().getId(), locationIds, service.getTypeOfService().getId(), service.getDescription(), service.getPrice(), service.getAddress());
    }

    public void deleteService(UUID id, Principal principal) {
        Service service = serviceRepository.findById(id).orElseThrow(() -> new ServiceNotFound("Service does not exist"));

        User user = userRepository.findByEmail(principal.getName()).orElseThrow(() -> new UserNotFound(principal.getName()));

        if (!service.getUser().getId().equals(user.getId()) && !user.getRole().equals("ADMIN")) {
            throw new ServiceNotFound("User does not own this service");
        }

        serviceRepository.deleteById(id);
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
        return new ServiceDTO.GetServiceResponse(service.getId(), getUserResponse, getLocationResponseList, getTypeOfServiceResponse, service.getDescription(), service.getPrice(), service.getAddress(), service.getServiceReviews());
    }

    private String uploadFile(MultipartFile file) throws IOException {
        if (file.getSize() > 5 * 1024 * 1024) throw new InvalidImages("Max 5MB");
        if (ImageIO.read(file.getInputStream()) == null) throw new InvalidImages("Not a valid image");

        String type = file.getContentType();
        String ext = switch (type == null ? "" : type) {
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            default -> ".jpg";
        };
        String key = "services/" + UUID.randomUUID() + ext;

        s3Client.putObject(PutObjectRequest.builder()
                        .bucket(bucketName).key(key)
                        .contentType(type)
                        .cacheControl("public, max-age=31536000")
                        .build(),
                RequestBody.fromBytes(file.getBytes()));

        return publicUrl + "/" + key;
    }

    private void deleteFile(String url) {
        String key = url.substring(publicUrl.length() + 1);
        s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucketName).key(key).build());
    }
}
