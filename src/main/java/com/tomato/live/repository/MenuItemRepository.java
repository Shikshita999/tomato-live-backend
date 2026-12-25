package com.tomato.live.repository;

import com.tomato.live.entity.MenuItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MenuItemRepository extends JpaRepository<MenuItem, String> {
    List<MenuItem> findByRestaurantIdAndAvailableTrueOrderByCategoryAscNameAsc(String restaurantId);
    List<MenuItem> findByRestaurantIdOrderByCategoryAscNameAsc(String restaurantId);
    List<MenuItem> findByAvailableTrueOrderByRatingDescNameAsc();
}
