package com.tomato.live.controller;

import com.tomato.live.dispatch.RiderGeoStore;
import com.tomato.live.dto.EvalActorsDto.*;
import com.tomato.live.entity.*;
import com.tomato.live.repository.CustomerRepository;
import com.tomato.live.repository.DeliveryOfferRepository;
import com.tomato.live.repository.OrderRepository;
import com.tomato.live.repository.RestaurantRepository;
import com.tomato.live.repository.RiderRepository;
import com.tomato.live.repository.UserRepository;
import com.tomato.live.security.JwtTokenProvider;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.*;

/**
 * Evaluation simulator endpoint allowing test harnesses to seed customers, restaurants,
 * and riders with coordinates and capacity in a single call.
 */
@RestController
@RequestMapping("/api/eval")
@Tag(name = "Evaluation Simulator", description = "Seed actors and coordinates for automated evaluation")
public class EvalController {

    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final RestaurantRepository restaurantRepository;
    private final RiderRepository riderRepository;
    private final OrderRepository orderRepository;
    private final DeliveryOfferRepository deliveryOfferRepository;
    private final RiderGeoStore riderGeoStore;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;

    public EvalController(UserRepository userRepository,
                          CustomerRepository customerRepository,
                          RestaurantRepository restaurantRepository,
                          RiderRepository riderRepository,
                          OrderRepository orderRepository,
                          DeliveryOfferRepository deliveryOfferRepository,
                          RiderGeoStore riderGeoStore,
                          PasswordEncoder passwordEncoder,
                          JwtTokenProvider jwtTokenProvider) {
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.restaurantRepository = restaurantRepository;
        this.riderRepository = riderRepository;
        this.orderRepository = orderRepository;
        this.deliveryOfferRepository = deliveryOfferRepository;
        this.riderGeoStore = riderGeoStore;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @PostMapping("/actors")
    @Transactional
    @Operation(summary = "Seed customers, restaurants, and riders with coordinates and rider_capacity")
    public ResponseEntity<EvalActorsResponse> seedActors(@RequestBody EvalActorsRequest request) {
        List<CreatedActor> customers = new ArrayList<>();
        List<CreatedActor> restaurants = new ArrayList<>();
        List<CreatedActor> riders = new ArrayList<>();
        Map<String, String> tokens = new LinkedHashMap<>();

        int defaultCap = request.riderCapacity() != null && request.riderCapacity() > 0 ? request.riderCapacity() : 2;

        if (request.customers() != null) {
            for (ActorInput input : request.customers()) {
                String id = input.id() != null && !input.id().isBlank() ? input.id() : "cust-" + UUID.randomUUID().toString().substring(0, 8);
                String username = input.username() != null ? input.username() : "user_" + id;
                String userId = upsertUser(username, input.password(), Role.CUSTOMER, id);

                Customer c = customerRepository.findById(id).orElse(new Customer());
                c.setId(id);
                c.setName(input.name() != null ? input.name() : "Customer " + id);
                c.setLatitude(input.latitude() != null ? input.latitude() : 12.9716);
                c.setLongitude(input.longitude() != null ? input.longitude() : 77.5946);
                c.setUserId(userId);
                customerRepository.save(c);

                String token = jwtTokenProvider.generateToken(userId, username, Role.CUSTOMER, id);
                customers.add(new CreatedActor(id, Role.CUSTOMER.name(), username, token));
                tokens.put(id, token);
            }
        }

        if (request.restaurants() != null) {
            for (ActorInput input : request.restaurants()) {
                String id = input.id() != null && !input.id().isBlank() ? input.id() : "rest-" + UUID.randomUUID().toString().substring(0, 8);
                String username = input.username() != null ? input.username() : "user_" + id;
                String userId = upsertUser(username, input.password(), Role.RESTAURANT, id);

                Restaurant r = restaurantRepository.findById(id).orElse(new Restaurant());
                r.setId(id);
                r.setName(input.name() != null ? input.name() : "Restaurant " + id);
                r.setLatitude(input.latitude() != null ? input.latitude() : 12.9716);
                r.setLongitude(input.longitude() != null ? input.longitude() : 77.5946);
                r.setAvgPrepMinutes(input.avgPrepMinutes() != null ? input.avgPrepMinutes() : 15);
                r.setActive(true);
                r.setUserId(userId);
                restaurantRepository.save(r);

                String token = jwtTokenProvider.generateToken(userId, username, Role.RESTAURANT, id);
                restaurants.add(new CreatedActor(id, Role.RESTAURANT.name(), username, token));
                tokens.put(id, token);
            }
        }

        if (request.riders() != null) {
            for (ActorInput input : request.riders()) {
                String id = input.id() != null && !input.id().isBlank() ? input.id() : "rider-" + UUID.randomUUID().toString().substring(0, 8);
                String username = input.username() != null ? input.username() : "user_" + id;
                String userId = upsertUser(username, input.password(), Role.RIDER, id);

                Rider rider = riderRepository.findById(id).orElse(new Rider());
                rider.setId(id);
                rider.setName(input.name() != null ? input.name() : "Rider " + id);
                rider.setCapacity(input.capacity() != null && input.capacity() > 0 ? input.capacity() : defaultCap);
                rider.setUserId(userId);
                if (input.latitude() != null && input.longitude() != null) {
                    rider.setLatitude(input.latitude());
                    rider.setLongitude(input.longitude());
                    rider.setStatus(RiderStatus.ONLINE);
                    rider.setLastLocationAt(Instant.now());
                    riderGeoStore.updateRiderLocation(id, input.latitude(), input.longitude());
                }
                riderRepository.save(rider);

                String token = jwtTokenProvider.generateToken(userId, username, Role.RIDER, id);
                riders.add(new CreatedActor(id, Role.RIDER.name(), username, token));
                tokens.put(id, token);
            }
        }

        return ResponseEntity.ok(new EvalActorsResponse(customers, restaurants, riders, tokens));
    }

    @GetMapping("/audit")
    @Transactional(readOnly = true)
    @Operation(summary = "Verify database-level dispatch invariants (no duplicate assignments, no capacity overflows)")
    public ResponseEntity<Map<String, Object>> auditInvariants() {
        List<Order> allOrders = orderRepository.findAll();
        List<Rider> allRiders = riderRepository.findAll();
        List<DeliveryOffer> allOffers = deliveryOfferRepository.findAll();

        Map<String, Long> acceptedOffersPerOrder = new HashMap<>();
        for (DeliveryOffer offer : allOffers) {
            if (offer.getStatus() == OfferStatus.ACCEPTED) {
                acceptedOffersPerOrder.merge(offer.getOrderId(), 1L, Long::sum);
            }
        }
        long duplicateOrderAssignments = acceptedOffersPerOrder.values().stream().filter(c -> c > 1).count();
        long capacityViolations = allRiders.stream().filter(r -> r.getActiveOrdersCount() > r.getCapacity()).count();

        Map<String, Long> statusCounts = new LinkedHashMap<>();
        for (Order o : allOrders) {
            statusCounts.merge(o.getStatus().name(), 1L, Long::sum);
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("total_orders", allOrders.size());
        summary.put("total_riders", allRiders.size());
        summary.put("order_status_counts", statusCounts);
        summary.put("orders_assigned_count", allOrders.stream().filter(o -> o.getRiderId() != null).count());
        summary.put("duplicate_order_assignments", duplicateOrderAssignments);
        summary.put("capacity_violations", capacityViolations);
        return ResponseEntity.ok(summary);
    }

    private String upsertUser(String username, String rawPassword, Role role, String actorId) {
        String pwd = (rawPassword != null && !rawPassword.isBlank()) ? rawPassword : "evalpass123";
        Optional<User> existing = userRepository.findByUsername(username);
        if (existing.isPresent()) {
            User u = existing.get();
            u.setActorId(actorId);
            u.setRole(role);
            return userRepository.save(u).getId();
        }
        User user = new User(UUID.randomUUID().toString(), username, passwordEncoder.encode(pwd), role, actorId);
        return userRepository.save(user).getId();
    }
}
