package com.krejto.server.model.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "SERVICES")
public class Service {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne
    @JoinColumn(name = "provider_id", nullable = false)
    private User user;

    @ManyToMany
    @JoinTable(name = "locations_ids", joinColumns = {@JoinColumn(name = "service_id")},  inverseJoinColumns = {@JoinColumn(name = "location_id")})
    private List<Location> locations = new ArrayList<>();

    @ManyToOne
    @JoinColumn(name = "type_of_service_id", nullable = false)
    private TypeOfService typeOfService;

    @Column(nullable = false)
    private String description;

    @Column(nullable = false)
    private BigDecimal price;

    private String address;

    @OneToMany(mappedBy = "service", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ServiceReview> serviceReviews = new ArrayList<>();

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "urls", columnDefinition = "text[]", nullable = false)
    private List<String> urls = new ArrayList<>();

    public Service() {}

    public Service(User user, List<Location> locations, TypeOfService typeOfService, String description, BigDecimal price, String address, List<String> urls) {
        this.user = user;
        this.locations = locations;
        this.typeOfService = typeOfService;
        this.description = description;
        this.price = price;
        this.address = address;
        this.urls = urls;
    }

    public UUID getId() {
        return id;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public User getUser() {
        return user;
    }

    public void setLocations(List<Location> locations) {
        this.locations = locations;
    }

    public List<Location> getLocations() {
        return locations;
    }

    public void setTypeOfService(TypeOfService typeOfService) {
        this.typeOfService = typeOfService;
    }

    public TypeOfService getTypeOfService() {
        return typeOfService;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getAddress() {
        return address;
    }

    public void setServiceReviews(List<ServiceReview> serviceReviews) {
        this.serviceReviews = serviceReviews;
    }

    public List<ServiceReview> getServiceReviews() {
        return serviceReviews;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public List<String> getUrls() {
        return urls;
    }

    public void setUrls(List<String> urls) {
        this.urls = urls;
    }
}
