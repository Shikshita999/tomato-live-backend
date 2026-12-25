package com.tomato.live.controller;

import com.tomato.live.dispatch.DispatchQueue;
import com.tomato.live.entity.Order;
import com.tomato.live.entity.Restaurant;
import com.tomato.live.entity.Rider;
import com.tomato.live.entity.RiderStatus;
import com.tomato.live.repository.CustomerRepository;
import com.tomato.live.repository.OrderRepository;
import com.tomato.live.repository.RestaurantRepository;
import com.tomato.live.repository.RiderRepository;
import com.tomato.live.repository.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@Tag(name = "Admin", description = "Platform-wide operations metrics, users, restaurants, orders, and rider fleet overview")
public class AdminController {

    private final OrderRepository orderRepository;
    private final RiderRepository riderRepository;
    private final RestaurantRepository restaurantRepository;
    private final CustomerRepository customerRepository;
    private final UserRepository userRepository;
    private final DispatchQueue dispatchQueue;

    public AdminController(OrderRepository orderRepository,
                           RiderRepository riderRepository,
                           RestaurantRepository restaurantRepository,
                           CustomerRepository customerRepository,
                           UserRepository userRepository,
                           DispatchQueue dispatchQueue) {
        this.orderRepository = orderRepository;
        this.riderRepository = riderRepository;
        this.restaurantRepository = restaurantRepository;
        this.customerRepository = customerRepository;
        this.userRepository = userRepository;
        this.dispatchQueue = dispatchQueue;
    }

    public record SafeUserView(String id, String username, String role, String actorId, Instant createdAt) {}

    public record SafeOrderView(String id, String customerId, String restaurantId, String riderId,
                                String status, String paymentStatus, BigDecimal amount, Instant createdAt) {}

    @GetMapping("/overview")
    @Operation(summary = "Get platform KPIs, order breakdown, sanitized users, restaurants, recent orders, and rider fleet")
    public ResponseEntity<Map<String, Object>> overview() {
        List<Order> orders = orderRepository.findAllByOrderByCreatedAtDesc();
        List<Rider> riders = riderRepository.findAll();
        List<Restaurant> restaurants = restaurantRepository.findAll();

        Map<String, Long> statusBreakdown = new LinkedHashMap<>();
        BigDecimal totalRevenue = BigDecimal.ZERO;
        for (Order order : orders) {
            statusBreakdown.merge(order.getStatus().name(), 1L, Long::sum);
            if (order.getAmount() != null && !"CANCELLED".equals(order.getStatus().name())) {
                totalRevenue = totalRevenue.add(order.getAmount());
            }
        }

        long onlineRiders = riders.stream().filter(r -> r.getStatus() == RiderStatus.ONLINE).count();

        // Never expose passwordHash in admin responses
        List<SafeUserView> users = userRepository.findAll().stream()
                .map(u -> new SafeUserView(u.getId(), u.getUsername(), u.getRole().name(), u.getActorId(), u.getCreatedAt()))
                .toList();

        List<SafeOrderView> recentOrders = orders.stream()
                .limit(20)
                .map(o -> new SafeOrderView(
                        o.getId(), o.getCustomerId(), o.getRestaurantId(), o.getRiderId(),
                        o.getStatus().name(), o.getPaymentStatus().name(), o.getAmount(), o.getCreatedAt()))
                .toList();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total_orders", orders.size());
        result.put("total_users", users.size());
        result.put("total_customers", customerRepository.count());
        result.put("total_restaurants", restaurants.size());
        result.put("total_riders", riders.size());
        result.put("online_riders", onlineRiders);
        result.put("dispatch_queue_depth", dispatchQueue.getQueueDepth());
        result.put("gross_order_value", totalRevenue);
        result.put("order_status_breakdown", statusBreakdown);
        result.put("riders", riders);
        result.put("restaurants", restaurants);
        result.put("users", users);
        result.put("recent_orders", recentOrders);
        return ResponseEntity.ok(result);
    }
}
