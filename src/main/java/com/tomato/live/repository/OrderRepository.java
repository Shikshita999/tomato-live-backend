package com.tomato.live.repository;

import com.tomato.live.entity.Order;
import com.tomato.live.entity.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id")
    Optional<Order> findByIdForUpdate(@Param("id") String id);

    List<Order> findByRiderIdAndStatusIn(String riderId, List<OrderStatus> statuses);

    List<Order> findByCustomerIdOrderByCreatedAtDesc(String customerId);

    List<Order> findByRestaurantIdOrderByCreatedAtDesc(String restaurantId);

    List<Order> findByRiderIdOrderByCreatedAtDesc(String riderId);

    List<Order> findAllByOrderByCreatedAtDesc();

    List<Order> findByStatusAndRiderIdIsNull(OrderStatus status);

    long countByStatusAndRiderIdIsNull(OrderStatus status);
}
