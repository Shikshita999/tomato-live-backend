package com.tomato.live.controller;

import com.tomato.live.entity.Customer;
import com.tomato.live.entity.Restaurant;
import com.tomato.live.entity.Rider;
import com.tomato.live.repository.CustomerRepository;
import com.tomato.live.repository.RestaurantRepository;
import com.tomato.live.repository.RiderRepository;
import com.tomato.live.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/profile")
@Tag(name = "Profile", description = "Authenticated user profile and actor coordinate updates")
public class ProfileController {

    private final CustomerRepository customerRepository;
    private final RestaurantRepository restaurantRepository;
    private final RiderRepository riderRepository;

    public ProfileController(CustomerRepository customerRepository,
                             RestaurantRepository restaurantRepository,
                             RiderRepository riderRepository) {
        this.customerRepository = customerRepository;
        this.restaurantRepository = restaurantRepository;
        this.riderRepository = riderRepository;
    }

    public record UpdateProfileRequest(
            String name,
            String phone,
            @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
            @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude
    ) {}

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "Get current authenticated user's profile and linked actor record")
    public ResponseEntity<Map<String, Object>> getProfile(@AuthenticationPrincipal CustomUserDetails user) {
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("user_id", user.getUserId());
        profile.put("username", user.getUsername());
        profile.put("role", user.getRole().name());
        profile.put("actor_id", user.getActorId());

        if (user.getActorId() != null) {
            switch (user.getRole()) {
                case CUSTOMER -> customerRepository.findById(user.getActorId()).ifPresent(c -> {
                    profile.put("name", c.getName());
                    profile.put("phone", c.getPhone());
                    profile.put("latitude", c.getLatitude());
                    profile.put("longitude", c.getLongitude());
                });
                case RESTAURANT -> restaurantRepository.findById(user.getActorId()).ifPresent(r -> {
                    profile.put("name", r.getName());
                    profile.put("latitude", r.getLatitude());
                    profile.put("longitude", r.getLongitude());
                    profile.put("avg_prep_minutes", r.getAvgPrepMinutes());
                });
                case RIDER -> riderRepository.findById(user.getActorId()).ifPresent(d -> {
                    profile.put("name", d.getName());
                    profile.put("status", d.getStatus().name());
                    profile.put("capacity", d.getCapacity());
                    profile.put("active_orders_count", d.getActiveOrdersCount());
                    profile.put("latitude", d.getLatitude());
                    profile.put("longitude", d.getLongitude());
                });
                case ADMIN -> profile.put("name", "Platform Administrator");
            }
        }
        return ResponseEntity.ok(profile);
    }

    @PutMapping
    @Transactional
    @Operation(summary = "Update display name or coordinates for the authenticated user")
    public ResponseEntity<Map<String, Object>> updateProfile(
            @Valid @RequestBody UpdateProfileRequest request,
            @AuthenticationPrincipal CustomUserDetails user) {
        if (user.getActorId() != null) {
            switch (user.getRole()) {
                case CUSTOMER -> customerRepository.findById(user.getActorId()).ifPresent(c -> {
                    if (request.name() != null && !request.name().isBlank()) c.setName(request.name().trim());
                    if (request.phone() != null) c.setPhone(request.phone().trim());
                    if (request.latitude() != null) c.setLatitude(request.latitude());
                    if (request.longitude() != null) c.setLongitude(request.longitude());
                    customerRepository.save(c);
                });
                case RESTAURANT -> restaurantRepository.findById(user.getActorId()).ifPresent(r -> {
                    if (request.name() != null && !request.name().isBlank()) r.setName(request.name().trim());
                    if (request.latitude() != null) r.setLatitude(request.latitude());
                    if (request.longitude() != null) r.setLongitude(request.longitude());
                    restaurantRepository.save(r);
                });
                case RIDER -> riderRepository.findById(user.getActorId()).ifPresent(d -> {
                    if (request.name() != null && !request.name().isBlank()) d.setName(request.name().trim());
                    riderRepository.save(d);
                });
                case ADMIN -> {}
            }
        }
        return getProfile(user);
    }
}
