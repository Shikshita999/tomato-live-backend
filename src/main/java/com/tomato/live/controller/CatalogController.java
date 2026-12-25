package com.tomato.live.controller;

import com.tomato.live.entity.MenuItem;
import com.tomato.live.entity.Restaurant;
import com.tomato.live.entity.Role;
import com.tomato.live.exception.ForbiddenException;
import com.tomato.live.exception.ResourceNotFoundException;
import com.tomato.live.repository.MenuItemRepository;
import com.tomato.live.repository.RestaurantRepository;
import com.tomato.live.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api")
@Tag(name = "Catalog", description = "Restaurant discovery, search/filtering, and menu item management")
public class CatalogController {

    private final RestaurantRepository restaurantRepository;
    private final MenuItemRepository menuItemRepository;

    public CatalogController(RestaurantRepository restaurantRepository,
                             MenuItemRepository menuItemRepository) {
        this.restaurantRepository = restaurantRepository;
        this.menuItemRepository = menuItemRepository;
    }

    public record CreateMenuItemRequest(
            @NotBlank String name,
            String description,
            String category,
            @NotNull @Positive BigDecimal price,
            Boolean veg,
            String imageUrl
    ) {}

    public record TopDishResponse(
            String id,
            String restaurantId,
            String restaurantName,
            String name,
            String description,
            String category,
            BigDecimal price,
            double rating,
            boolean veg,
            boolean demoData,
            String imageUrl
    ) {}

    @GetMapping("/restaurants")
    @Operation(summary = "List active partner restaurants with optional search, cuisine filter, and sort")
    public ResponseEntity<List<Restaurant>> listRestaurants(
            @RequestParam(value = "q", required = false) String query,
            @RequestParam(value = "cuisine", required = false) String cuisine,
            @RequestParam(value = "sort", required = false) String sort) {
        String normalizedQ = query != null ? query.trim().toLowerCase() : "";
        String normalizedCuisine = cuisine != null ? cuisine.trim().toLowerCase() : "";

        Comparator<Restaurant> comparator = switch (sort != null ? sort.toLowerCase() : "rating") {
            case "prep" -> Comparator.comparingInt(Restaurant::getAvgPrepMinutes);
            case "price_asc" -> Comparator.comparingInt(Restaurant::getPriceForTwo);
            case "price_desc" -> Comparator.comparingInt(Restaurant::getPriceForTwo).reversed();
            default -> Comparator.comparingDouble(Restaurant::getRating).reversed();
        };

        List<Restaurant> restaurants = restaurantRepository.findAll().stream()
                .filter(Restaurant::isActive)
                .filter(r -> normalizedQ.isEmpty()
                        || r.getName().toLowerCase().contains(normalizedQ)
                        || (r.getCuisine() != null && r.getCuisine().toLowerCase().contains(normalizedQ))
                        || (r.getAreaName() != null && r.getAreaName().toLowerCase().contains(normalizedQ)))
                .filter(r -> normalizedCuisine.isEmpty()
                        || "all".equals(normalizedCuisine)
                        || (r.getCuisine() != null && r.getCuisine().toLowerCase().contains(normalizedCuisine)))
                .sorted(comparator)
                .toList();
        return ResponseEntity.ok(restaurants);
    }

    @GetMapping("/dishes/top")
    @Operation(summary = "List top-rated available dishes across active restaurants")
    public ResponseEntity<List<TopDishResponse>> topDishes(
            @RequestParam(value = "q", required = false) String query,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "limit", defaultValue = "8") int limit) {
        String normalizedQ = query != null ? query.trim().toLowerCase() : "";
        String normalizedCat = category != null ? category.trim().toLowerCase() : "";

        Map<String, Restaurant> activeById = restaurantRepository.findAll().stream()
                .filter(Restaurant::isActive)
                .collect(Collectors.toMap(Restaurant::getId, Function.identity()));

        List<TopDishResponse> dishes = menuItemRepository.findByAvailableTrueOrderByRatingDescNameAsc().stream()
                .filter(item -> activeById.containsKey(item.getRestaurantId()))
                .filter(item -> normalizedQ.isEmpty()
                        || item.getName().toLowerCase().contains(normalizedQ)
                        || (item.getCategory() != null && item.getCategory().toLowerCase().contains(normalizedQ))
                        || (item.getDescription() != null && item.getDescription().toLowerCase().contains(normalizedQ)))
                .filter(item -> normalizedCat.isEmpty()
                        || "all".equals(normalizedCat)
                        || (item.getCategory() != null && item.getCategory().toLowerCase().contains(normalizedCat)))
                .limit(Math.max(1, Math.min(limit, 24)))
                .map(item -> {
                    Restaurant rest = activeById.get(item.getRestaurantId());
                    return new TopDishResponse(
                            item.getId(),
                            item.getRestaurantId(),
                            rest.getName(),
                            item.getName(),
                            item.getDescription(),
                            item.getCategory(),
                            item.getPrice(),
                            item.getRating(),
                            item.isVeg(),
                            item.isDemoData(),
                            item.getImageUrl() != null ? item.getImageUrl() : rest.getImageUrl()
                    );
                })
                .toList();
        return ResponseEntity.ok(dishes);
    }

    @GetMapping("/restaurants/{id}/menu")
    @Operation(summary = "List available menu items for a restaurant")
    public ResponseEntity<List<MenuItem>> getMenu(@PathVariable("id") String id) {
        if (!restaurantRepository.existsById(id)) {
            throw new ResourceNotFoundException("Restaurant not found: " + id);
        }
        return ResponseEntity.ok(menuItemRepository.findByRestaurantIdAndAvailableTrueOrderByCategoryAscNameAsc(id));
    }

    @PostMapping("/restaurants/{id}/menu")
    @Operation(summary = "Add a new dish to a restaurant menu (RESTAURANT or ADMIN)")
    public ResponseEntity<MenuItem> addMenuItem(
            @PathVariable("id") String id,
            @Valid @RequestBody CreateMenuItemRequest request,
            @AuthenticationPrincipal CustomUserDetails user) {
        if (!restaurantRepository.existsById(id)) {
            throw new ResourceNotFoundException("Restaurant not found: " + id);
        }
        if (user != null && user.getRole() == Role.RESTAURANT && user.getActorId() != null
                && !user.getActorId().equals(id)) {
            throw new ForbiddenException("Restaurant can only add menu items to its own store");
        }
        MenuItem item = new MenuItem(
                null,
                id,
                request.name(),
                request.description(),
                request.category() != null && !request.category().isBlank() ? request.category() : "Mains",
                request.price(),
                request.veg() == null || request.veg(),
                request.imageUrl()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(menuItemRepository.save(item));
    }
}
