package com.tomato.live.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.entity.Order;
import com.tomato.live.entity.OrderStatus;
import com.tomato.live.entity.PaymentStatus;
import com.tomato.live.payment.HmacSignatureVerifier;
import com.tomato.live.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthAndOrderFlowIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private HmacSignatureVerifier hmacVerifier;
    @Autowired private OrderRepository orderRepository;
    @Autowired private DeliveryOfferRepository offerRepository;
    @Autowired private PaymentEventRepository paymentEventRepository;
    @Autowired private IdempotencyRecordRepository idempotencyRepository;
    @Autowired private OrderStatusHistoryRepository historyRepository;
    @Autowired private RiderRepository riderRepository;
    @Autowired private RestaurantRepository restaurantRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private UserRepository userRepository;

    private String customerToken;
    private String restaurantToken;
    private String riderToken;

    @BeforeEach
    void cleanAndSeedActors() throws Exception {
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
                  "rider_capacity": 2,
                  "customers": [{"id": "cust-1", "name": "Alice", "latitude": 12.9750, "longitude": 77.5990}],
                  "restaurants": [{"id": "rest-1", "name": "Spice Villa", "latitude": 12.9716, "longitude": 77.5946}],
                  "riders": [{"id": "rider-1", "name": "Bob Rider", "latitude": 12.9720, "longitude": 77.5950, "capacity": 2}]
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/eval/actors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(actorsJson))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        customerToken = root.get("tokens").get("cust-1").asText();
        restaurantToken = root.get("tokens").get("rest-1").asText();
        riderToken = root.get("tokens").get("rider-1").asText();
    }

    @Test
    void jwtAuthenticationAndRoleAuthorizationAreEnforced() throws Exception {
        String orderBody = """
                {"customer_id":"cust-1","restaurant_id":"rest-1","amount":250.00,"delivery_latitude":12.975,"delivery_longitude":77.599}
                """;

        // Unauthenticated -> 401
        mockMvc.perform(post("/api/orders")
                        .header("Idempotency-Key", "idem-unauth")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderBody))
                .andExpect(status().isUnauthorized());

        // Rider trying to create an order -> 403
        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + riderToken)
                        .header("Idempotency-Key", "idem-forbidden")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderBody))
                .andExpect(status().isForbidden());

        // Customer trying to update rider location -> 403
        mockMvc.perform(post("/api/riders/rider-1/location")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.97,\"longitude\":77.59}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void orderCreationIdempotencyAndInvalidTransitionsWork() throws Exception {
        String orderBody = """
                {"customer_id":"cust-1","restaurant_id":"rest-1","amount":300.00,"delivery_latitude":12.975,"delivery_longitude":77.599,"items_summary":"Biryani x1"}
                """;

        // First request creates order
        MvcResult res1 = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + customerToken)
                        .header("Idempotency-Key", "idem-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PLACED"))
                .andReturn();

        String orderId1 = objectMapper.readTree(res1.getResponse().getContentAsString()).get("id").asText();

        // Duplicate request with same Idempotency-Key returns same order without creating a second one
        MvcResult res2 = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + customerToken)
                        .header("Idempotency-Key", "idem-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderBody))
                .andExpect(status().isOk())
                .andReturn();

        String orderId2 = objectMapper.readTree(res2.getResponse().getContentAsString()).get("id").asText();
        assertThat(orderId2).isEqualTo(orderId1);
        assertThat(orderRepository.count()).isEqualTo(1);

        // Same Idempotency-Key with DIFFERENT payload -> 409 Conflict
        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + customerToken)
                        .header("Idempotency-Key", "idem-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderBody.replace("300.00", "999.00")))
                .andExpect(status().isConflict());

        // Illegal transition PLACED -> DELIVERED -> 400
        mockMvc.perform(post("/api/orders/" + orderId1 + "/status")
                        .header("Authorization", "Bearer " + restaurantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DELIVERED\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));

        // Valid transition PLACED -> ACCEPTED
        mockMvc.perform(post("/api/orders/" + orderId1 + "/status")
                        .header("Authorization", "Bearer " + restaurantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACCEPTED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
    }

    @Test
    void paymentWebhookVerifiesSignaturePreventsReplayAndAcceptsPayment() throws Exception {
        String orderBody = """
                {"customer_id":"cust-1","restaurant_id":"rest-1","amount":100.00,"delivery_latitude":12.975,"delivery_longitude":77.599}
                """;
        MvcResult created = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + customerToken)
                        .header("Idempotency-Key", "idem-pay-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderBody))
                .andExpect(status().isCreated())
                .andReturn();
        String orderId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        String webhookPayload = String.format(
                "{\"id\":\"evt_101\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\"%s\",\"amount\":100}}",
                orderId
        );

        // Invalid signature -> 401
        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Signature", "bad-signature")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookPayload))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_SIGNATURE"));

        assertThat(orderRepository.findById(orderId).orElseThrow().getPaymentStatus()).isEqualTo(PaymentStatus.PENDING);

        // Valid signature -> PAID
        String validSig = hmacVerifier.computeHexSignature(webhookPayload);
        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Signature", validSig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.duplicate").value(false));

        assertThat(orderRepository.findById(orderId).orElseThrow().getPaymentStatus()).isEqualTo(PaymentStatus.PAID);

        // Replay same webhook -> duplicate=true, not reprocessed
        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Signature", validSig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicate").value(true))
                .andExpect(jsonPath("$.status").value("ALREADY_PROCESSED"));
    }

    @Test
    void sseTrackingAndAiSupportReturnRealDatabaseState() throws Exception {
        String orderBody = """
                {"customer_id":"cust-1","restaurant_id":"rest-1","amount":150.00,"delivery_latitude":12.975,"delivery_longitude":77.599}
                """;
        MvcResult created = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + customerToken)
                        .header("Idempotency-Key", "idem-track-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(orderBody))
                .andExpect(status().isCreated())
                .andReturn();
        String orderId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        // SSE endpoint streams tracking event
        MvcResult sseResult = mockMvc.perform(get("/api/orders/" + orderId + "/track")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andReturn();
        String sseContent = sseResult.getResponse().getContentAsString();
        assertThat(sseContent).contains("event:tracking");
        assertThat(sseContent).contains(orderId);
        assertThat(sseContent).contains("PLACED");

        // AI Support classifies PAYMENT_PENDING for unpaid PLACED order
        mockMvc.perform(post("/api/support/ask")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"order_id\":\"%s\",\"question\":\"Why is my order late?\"}", orderId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PLACED"))
                .andExpect(jsonPath("$.delay_reason").value("PAYMENT_PENDING"));

        // Update order to READY without rider -> RIDER_UNAVAILABLE
        Order order = orderRepository.findById(orderId).orElseThrow();
        order.setPaymentStatus(PaymentStatus.PAID);
        order.setStatus(OrderStatus.READY);
        order.setReadyAt(Instant.now());
        orderRepository.save(order);

        mockMvc.perform(post("/api/support/ask")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"order_id\":\"%s\",\"question\":\"Where is my order?\"}", orderId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"))
                .andExpect(jsonPath("$.delay_reason").value("RIDER_UNAVAILABLE"))
                .andExpect(jsonPath("$.eta_minutes").isNumber());
    }
}
