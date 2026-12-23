package com.tomato.live.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.dispatch.DispatchService;
import com.tomato.live.dispatch.RiderGeoStore;
import com.tomato.live.entity.*;
import com.tomato.live.repository.*;
import com.tomato.live.scheduler.OfferTimeoutScheduler;
import com.tomato.live.scheduler.RiderOfflineScheduler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DispatchAndConcurrencyIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private DispatchService dispatchService;
    @Autowired private RiderGeoStore riderGeoStore;
    @Autowired private RiderOfflineScheduler riderOfflineScheduler;
    @Autowired private OfferTimeoutScheduler offerTimeoutScheduler;
    @Autowired private OrderRepository orderRepository;
    @Autowired private DeliveryOfferRepository offerRepository;
    @Autowired private RiderRepository riderRepository;
    @Autowired private RestaurantRepository restaurantRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private OrderStatusHistoryRepository historyRepository;
    @Autowired private IdempotencyRecordRepository idempotencyRepository;
    @Autowired private PaymentEventRepository paymentEventRepository;

    private String customerToken;
    private String restaurantToken;
    private String riderNearToken;
    private String riderFarToken;

    @BeforeEach
    void setupActors() throws Exception {
        historyRepository.deleteAll();
        offerRepository.deleteAll();
        paymentEventRepository.deleteAll();
        idempotencyRepository.deleteAll();
        orderRepository.deleteAll();
        riderRepository.deleteAll();
        restaurantRepository.deleteAll();
        customerRepository.deleteAll();
        userRepository.deleteAll();

        String actorsJson = """
                {
                  "rider_capacity": 1,
                  "customers": [
                    {"id": "cust-1", "name": "Alice", "latitude": 12.9760, "longitude": 77.6000}
                  ],
                  "restaurants": [
                    {"id": "rest-1", "name": "Burger Hub", "latitude": 12.9716, "longitude": 77.5946}
                  ],
                  "riders": [
                    {"id": "rider-near", "name": "Near Rider", "latitude": 12.9720, "longitude": 77.5950, "capacity": 1},
                    {"id": "rider-far", "name": "Far Rider", "latitude": 12.9900, "longitude": 77.6100, "capacity": 1}
                  ]
                }
                """;

        MvcResult res = mockMvc.perform(post("/api/eval/actors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(actorsJson))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode tokens = objectMapper.readTree(res.getResponse().getContentAsString()).get("tokens");
        customerToken = tokens.get("cust-1").asText();
        restaurantToken = tokens.get("rest-1").asText();
        riderNearToken = tokens.get("rider-near").asText();
        riderFarToken = tokens.get("rider-far").asText();
    }

    @Test
    void nearestRiderSelectionAndCapacityEnforcementWork() throws Exception {
        String order1Id = createAndReadyOrder("idem-near-1");

        // Wait briefly for async dispatch worker to create offer
        String offerId = awaitOfferForRider("rider-near", riderNearToken);
        assertThat(offerId).isNotBlank();

        // Near rider accepts offer -> capacity (1) is now full
        mockMvc.perform(post("/api/riders/rider-near/offers/" + offerId + "/accept")
                        .header("Authorization", "Bearer " + riderNearToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rider_id").value("rider-near"));

        Rider near = riderRepository.findById("rider-near").orElseThrow();
        assertThat(near.getActiveOrdersCount()).isEqualTo(1);

        // Second order becomes READY -> rider-near is at max capacity (1), so rider-far must be chosen!
        createAndReadyOrder("idem-near-2");
        String farOfferId = awaitOfferForRider("rider-far", riderFarToken);
        assertThat(farOfferId).isNotBlank();
    }

    @Test
    void riderGoesOfflineAfter60SecondsOfInactivity() {
        Rider near = riderRepository.findById("rider-near").orElseThrow();
        near.setLastLocationAt(Instant.now().minusSeconds(65));
        riderRepository.save(near);

        riderOfflineScheduler.markInactiveRidersOffline();

        Rider updated = riderRepository.findById("rider-near").orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(RiderStatus.OFFLINE);
        assertThat(riderGeoStore.getRiderLocation("rider-near")).isEmpty();
    }

    @Test
    void thirtySecondOfferExpirationCascadesToNextEligibleRider() throws Exception {
        // Ensure rider-far is freshly online
        mockMvc.perform(post("/api/riders/rider-far/location")
                        .header("Authorization", "Bearer " + riderFarToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.9900,\"longitude\":77.6100}"))
                .andExpect(status().isOk());

        String orderId = createReadyOrderDirect("ord-expire-1");
        DeliveryOffer initialOffer = dispatchService.dispatchOrder(orderId).orElseThrow();
        assertThat(initialOffer.getRiderId()).isEqualTo("rider-near");

        // Simulate 31 seconds passing
        initialOffer.setExpiresAt(Instant.now().minusSeconds(1));
        offerRepository.save(initialOffer);

        // Attempting to accept expired offer returns 410 Gone
        mockMvc.perform(post("/api/riders/rider-near/offers/" + initialOffer.getId() + "/accept")
                        .header("Authorization", "Bearer " + riderNearToken))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.code").value("OFFER_EXPIRED"));

        // Scheduler / dispatch cascades to rider-far
        offerTimeoutScheduler.processExpiredOffersAndPendingOrders();
        String farOfferId = awaitOfferForRider("rider-far", riderFarToken);
        assertThat(farOfferId).isNotBlank();
    }

    @Test
    void parallelDispatchAndConcurrentAcceptNeverCreateDuplicateAssignments() throws Exception {
        String orderId = createReadyOrderDirect("ord-race-1");

        // 1. Parallel dispatch race condition: 10 threads dispatch the same order simultaneously
        int threads = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch latch = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                latch.await();
                return dispatchService.dispatchOrder(orderId);
            }));
        }
        latch.countDown();
        for (Future<?> f : futures) {
            f.get(10, TimeUnit.SECONDS);
        }

        List<DeliveryOffer> offers = offerRepository.findByOrderId(orderId);
        assertThat(offers).hasSize(1);

        // 2. Two riders attempting to accept the same order simultaneously
        DeliveryOffer offer1 = offers.get(0);
        // Simulate a stale second offer on the same order for rider-far to test order-level locking
        DeliveryOffer offer2 = new DeliveryOffer();
        offer2.setOrderId(orderId);
        offer2.setRiderId("rider-far");
        offer2.setStatus(OfferStatus.PENDING);
        offer2.setExpiresAt(Instant.now().plusSeconds(30));
        offer2 = offerRepository.save(offer2);

        String o1Id = offer1.getId();
        String o2Id = offer2.getId();
        CountDownLatch acceptLatch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger(0);

        Future<?> f1 = pool.submit(() -> {
            acceptLatch.await();
            MvcResult r = mockMvc.perform(post("/api/riders/rider-near/offers/" + o1Id + "/accept")
                            .header("Authorization", "Bearer " + riderNearToken))
                    .andReturn();
            if (r.getResponse().getStatus() == 200) successCount.incrementAndGet();
            return null;
        });
        Future<?> f2 = pool.submit(() -> {
            acceptLatch.await();
            MvcResult r = mockMvc.perform(post("/api/riders/rider-far/offers/" + o2Id + "/accept")
                            .header("Authorization", "Bearer " + riderFarToken))
                    .andReturn();
            if (r.getResponse().getStatus() == 200) successCount.incrementAndGet();
            return null;
        });
        acceptLatch.countDown();
        f1.get(10, TimeUnit.SECONDS);
        f2.get(10, TimeUnit.SECONDS);
        pool.shutdownNow();

        assertThat(successCount.get()).isEqualTo(1);
        Order assignedOrder = orderRepository.findById(orderId).orElseThrow();
        assertThat(assignedOrder.getRiderId()).isIn("rider-near", "rider-far");
    }

    @Test
    void fullPickupDeliveryLifecycleAndPostPickupCancellationRejection() throws Exception {
        String orderId = createAndReadyOrder("idem-lifecycle-1");
        String offerId = awaitOfferForRider("rider-near", riderNearToken);
        assertThat(offerId).isNotBlank();

        mockMvc.perform(post("/api/riders/rider-near/offers/" + offerId + "/accept")
                        .header("Authorization", "Bearer " + riderNearToken))
                .andExpect(status().isOk());

        // Rider marks PICKED_UP
        mockMvc.perform(post("/api/orders/" + orderId + "/status")
                        .header("Authorization", "Bearer " + riderNearToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PICKED_UP\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PICKED_UP"));

        // Customer cannot cancel after PICKED_UP
        mockMvc.perform(post("/api/orders/" + orderId + "/status")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));

        // Rider marks DELIVERED -> activeOrdersCount decrements back to 0
        mockMvc.perform(post("/api/orders/" + orderId + "/status")
                        .header("Authorization", "Bearer " + riderNearToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DELIVERED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"));

        assertThat(riderRepository.findById("rider-near").orElseThrow().getActiveOrdersCount()).isZero();
    }

    private String createAndReadyOrder(String idemKey) throws Exception {
        String body = """
                {"customer_id":"cust-1","restaurant_id":"rest-1","amount":200.00,"delivery_latitude":12.976,"delivery_longitude":77.600}
                """;
        MvcResult created = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + customerToken)
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        String orderId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/orders/" + orderId + "/status")
                        .header("Authorization", "Bearer " + restaurantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACCEPTED\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/orders/" + orderId + "/status")
                        .header("Authorization", "Bearer " + restaurantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"READY\"}"))
                .andExpect(status().isOk());
        return orderId;
    }

    private String createReadyOrderDirect(String orderId) {
        Order order = new Order();
        order.setId(orderId);
        order.setCustomerId("cust-1");
        order.setRestaurantId("rest-1");
        order.setStatus(OrderStatus.READY);
        order.setPaymentStatus(PaymentStatus.PAID);
        order.setAmount(new BigDecimal("180.00"));
        order.setDeliveryLatitude(12.9760);
        order.setDeliveryLongitude(77.6000);
        order.setCreatedAt(Instant.now());
        order.setReadyAt(Instant.now());
        return orderRepository.save(order).getId();
    }

    private String awaitOfferForRider(String riderId, String token) throws Exception {
        for (int i = 0; i < 30; i++) {
            MvcResult res = mockMvc.perform(get("/api/riders/" + riderId + "/offers")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode offers = objectMapper.readTree(res.getResponse().getContentAsString()).get("offers");
            if (offers != null && offers.size() > 0) {
                return offers.get(0).get("offer_id").asText();
            }
            Thread.sleep(100);
        }
        return null;
    }
}
