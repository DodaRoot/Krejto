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
import lombok.extern.slf4j.Slf4j;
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

@Slf4j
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

        TypeOfService typeOfService = typeOfServiceRepository.findById(createServiceRequest.typeOfServiceId())
                .orElseThrow(() -> new LocationsOrTypesNonExistent("Type not found"));

        List<String> urls = uploadAll(createServiceRequest.files());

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
        List<MultipartFile> list = files == null ? List.of() : files;
        if (list.size() > 3) throw new InvalidImages("Max 3 images");
        List<String> urls = new ArrayList<>();
        try {
            for (MultipartFile f : list) urls.add(uploadFile(f));
            return urls;
        } catch (Exception e) {
            deleteFiles(urls);
            throw e instanceof RuntimeException re ? re : new RuntimeException(e);
        }
    }

    private void deleteFiles(List<String> urls) {
        for (String url : urls) {
            try { deleteFile(url); } catch (Exception ignored) {
                System.out.println(ignored.getMessage());
            }
        }
    }

    private String uploadFile(MultipartFile file) throws IOException {
        if (file.getSize() > 5 * 1024 * 1024) throw new InvalidImages("Max 5MB");
        if (ImageIO.read(file.getInputStream()) == null) throw new InvalidImages("Not a valid image");

        String type = file.getContentType();
        String ext = "image/png".equals(type) ? ".png" : ".jpg";
        String contentType = "image/png".equals(type) ? "image/png" : "image/jpeg";
        String key = "services/" + UUID.randomUUID() + ext;

        s3Client.putObject(PutObjectRequest.builder()
                        .bucket(bucketName).key(key)
                        .contentType(contentType)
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
