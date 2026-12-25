package com.tomato.live.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(
    name = "menu_items",
    indexes = {
        @Index(name = "idx_menu_restaurant", columnList = "restaurant_id")
    }
)
public class MenuItem {

    @Id
    @Column(length = 64)
    private String id;

    @Column(name = "restaurant_id", nullable = false, length = 64)
    private String restaurantId;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(length = 400)
    private String description;

    @Column(length = 64)
    private String category;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(nullable = false)
    private double rating = 4.6;

    @Column(nullable = false)
    private boolean veg = true;

    @Column(nullable = false)
    private boolean available = true;

    @Column(name = "demo_data", nullable = false)
    private boolean demoData = false;

    @Column(name = "image_url", length = 300)
    private String imageUrl;

    public MenuItem() {}

    public MenuItem(String id, String restaurantId, String name, String description,
                    String category, BigDecimal price, boolean veg, String imageUrl) {
        this.id = id;
        this.restaurantId = restaurantId;
        this.name = name;
        this.description = description;
        this.category = category;
        this.price = price;
        this.veg = veg;
        this.imageUrl = imageUrl;
    }

    public MenuItem(String id, String restaurantId, String name, String description,
                    String category, BigDecimal price, double rating, boolean veg, boolean demoData, String imageUrl) {
        this(id, restaurantId, name, description, category, price, veg, imageUrl);
        this.rating = rating;
        this.demoData = demoData;
    }

    @PrePersist
    public void prePersist() {
        if (this.id == null || this.id.isBlank()) {
            this.id = "item-" + UUID.randomUUID().toString().substring(0, 8);
        }
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getRestaurantId() { return restaurantId; }
    public void setRestaurantId(String restaurantId) { this.restaurantId = restaurantId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }

    public double getRating() { return rating; }
    public void setRating(double rating) { this.rating = rating; }

    public boolean isVeg() { return veg; }
    public void setVeg(boolean veg) { this.veg = veg; }

    public boolean isAvailable() { return available; }
    public void setAvailable(boolean available) { this.available = available; }

    public boolean isDemoData() { return demoData; }
    public void setDemoData(boolean demoData) { this.demoData = demoData; }

    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
}
