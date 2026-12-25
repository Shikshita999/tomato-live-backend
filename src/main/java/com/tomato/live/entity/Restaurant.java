package com.tomato.live.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "restaurants")
public class Restaurant {

    @Id
    @Column(length = 64)
    private String id;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(length = 120)
    private String cuisine = "Multi-Cuisine";

    @Column(nullable = false)
    private double rating = 4.5;

    @Column(name = "price_for_two", nullable = false)
    private int priceForTwo = 400;

    @Column(name = "area_name", length = 120)
    private String areaName = "Bengaluru Central";

    @Column(name = "image_url", length = 300)
    private String imageUrl;

    @Column(name = "demo_data", nullable = false)
    private boolean demoData = false;

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    @Column(name = "avg_prep_minutes", nullable = false)
    private int avgPrepMinutes = 15;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "user_id", length = 64)
    private String userId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public Restaurant() {}

    public Restaurant(String id, String name, double latitude, double longitude, int avgPrepMinutes, String userId) {
        this.id = id;
        this.name = name;
        this.latitude = latitude;
        this.longitude = longitude;
        this.avgPrepMinutes = avgPrepMinutes;
        this.userId = userId;
    }

    public Restaurant(String id, String name, String cuisine, double rating, int priceForTwo,
                      String areaName, String imageUrl, boolean demoData,
                      double latitude, double longitude, int avgPrepMinutes, String userId) {
        this(id, name, latitude, longitude, avgPrepMinutes, userId);
        this.cuisine = cuisine;
        this.rating = rating;
        this.priceForTwo = priceForTwo;
        this.areaName = areaName;
        this.imageUrl = imageUrl;
        this.demoData = demoData;
    }

    @PrePersist
    public void prePersist() {
        if (this.id == null || this.id.isBlank()) {
            this.id = "rest-" + UUID.randomUUID().toString().substring(0, 8);
        }
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getCuisine() { return cuisine; }
    public void setCuisine(String cuisine) { this.cuisine = cuisine; }

    public double getRating() { return rating; }
    public void setRating(double rating) { this.rating = rating; }

    public int getPriceForTwo() { return priceForTwo; }
    public void setPriceForTwo(int priceForTwo) { this.priceForTwo = priceForTwo; }

    public String getAreaName() { return areaName; }
    public void setAreaName(String areaName) { this.areaName = areaName; }

    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }

    public boolean isDemoData() { return demoData; }
    public void setDemoData(boolean demoData) { this.demoData = demoData; }

    public double getLatitude() { return latitude; }
    public void setLatitude(double latitude) { this.latitude = latitude; }

    public double getLongitude() { return longitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }

    public int getAvgPrepMinutes() { return avgPrepMinutes; }
    public void setAvgPrepMinutes(int avgPrepMinutes) { this.avgPrepMinutes = avgPrepMinutes; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
