package com.tomato.live.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.entity.Role;
import com.tomato.live.entity.User;
import com.tomato.live.repository.*;
import com.tomato.live.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CatalogAdminProfileIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtTokenProvider jwtTokenProvider;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private MenuItemRepository menuItemRepository;
    @Autowired private OrderStatusHistoryRepository historyRepository;
    @Autowired private DeliveryOfferRepository offerRepository;
    @Autowired private PaymentEventRepository paymentEventRepository;
    @Autowired private IdempotencyRecordRepository idempotencyRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private RiderRepository riderRepository;
    @Autowired private RestaurantRepository restaurantRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private UserRepository userRepository;

    private String customerToken;
    private String restaurantToken;
    private String riderToken;
    private String adminToken;

    @BeforeEach
    void setup() throws Exception {
        menuItemRepository.deleteAll();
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
                  "customers": [{"id": "cat-c1", "name": "Priya", "latitude": 12.976, "longitude": 77.600}],
                  "restaurants": [{"id": "cat-r1", "name": "Tomato Kitchen", "latitude": 12.9716, "longitude": 77.5946}],
                  "riders": [{"id": "cat-d1", "name": "Arjun", "latitude": 12.972, "longitude": 77.595, "capacity": 2}]
                }
                """;
        MvcResult res = mockMvc.perform(post("/api/eval/actors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(actorsJson))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode tokens = objectMapper.readTree(res.getResponse().getContentAsString()).get("tokens");
        customerToken = tokens.get("cat-c1").asText();
        restaurantToken = tokens.get("cat-r1").asText();
        riderToken = tokens.get("cat-d1").asText();

        String adminUid = UUID.randomUUID().toString();
        userRepository.save(new User(adminUid, "admin_test", passwordEncoder.encode("secret123"), Role.ADMIN, "admin-1"));
        adminToken = jwtTokenProvider.generateToken(adminUid, "admin_test", Role.ADMIN, "admin-1");
    }

    @Test
    void catalogMenuProfileAdminAndOrderHistoryEndpointsWorkEndToEnd() throws Exception {
        // Restaurant lists publicly & adds menu item
        mockMvc.perform(get("/api/restaurants"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("cat-r1"));

        mockMvc.perform(post("/api/restaurants/cat-r1/menu")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Burger\",\"price\":199.00}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/restaurants/cat-r1/menu")
                        .header("Authorization", "Bearer " + restaurantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Tomato Pasta\",\"category\":\"Mains\",\"price\":249.00,\"veg\":true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Tomato Pasta"));

        mockMvc.perform(get("/api/restaurants/cat-r1/menu"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Tomato Pasta"));

        mockMvc.perform(get("/api/restaurants?q=Tomato&sort=rating"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("cat-r1"));

        mockMvc.perform(get("/api/dishes/top?q=Pasta"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Tomato Pasta"))
                .andExpect(jsonPath("$[0].restaurantName").value("Tomato Kitchen"));

        // Customer creates order & checks role-scoped orders + history + SSE query token
        MvcResult ord = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + customerToken)
                        .header("Idempotency-Key", "cat-idem-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customer_id\":\"cat-c1\",\"restaurant_id\":\"cat-r1\",\"amount\":249.00,\"delivery_latitude\":12.976,\"delivery_longitude\":77.600,\"items_summary\":\"Tomato Pasta x1\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String orderId = objectMapper.readTree(ord.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/api/orders").header("Authorization", "Bearer " + restaurantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(orderId));

        mockMvc.perform(get("/api/orders").header("Authorization", "Bearer " + riderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/api/orders/" + orderId + "/history").header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].toStatus").value("PLACED"));

        // SSE query token authentication works for browser EventSource
        MvcResult sse = mockMvc.perform(get("/api/orders/" + orderId + "/track?token=" + customerToken))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(sse.getResponse().getContentAsString()).contains("event:tracking");

        // Rider profile endpoint
        mockMvc.perform(get("/api/riders/cat-d1").header("Authorization", "Bearer " + riderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Arjun"));

        // Profile GET & PUT
        mockMvc.perform(put("/api/profile")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Priya Nair\",\"phone\":\"+91-9900112233\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Priya Nair"));

        // Admin overview RBAC
        mockMvc.perform(get("/api/admin/overview").header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/overview").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_orders").value(1))
                .andExpect(jsonPath("$.online_riders").value(1))
                .andExpect(jsonPath("$.users[0].passwordHash").doesNotExist())
                .andExpect(jsonPath("$.restaurants[0].id").value("cat-r1"))
                .andExpect(jsonPath("$.recent_orders[0].id").value(orderId));
    }
}
