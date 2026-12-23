package com.tomato.live.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.tomato.live.entity.OrderStatus;
import com.tomato.live.entity.PaymentStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.Instant;

public class OrderDtos {

    public record CreateOrderRequest(
            @JsonProperty("customer_id") @JsonAlias({"customerId"})
            @NotBlank(message = "customer_id is required")
            String customerId,

            @JsonProperty("restaurant_id") @JsonAlias({"restaurantId"})
            @NotBlank(message = "restaurant_id is required")
            String restaurantId,

            @NotNull(message = "amount is required")
            @Positive(message = "amount must be positive")
            BigDecimal amount,

            @JsonProperty("delivery_latitude") @JsonAlias({"deliveryLatitude", "lat", "latitude"})
            @NotNull(message = "delivery_latitude is required")
            @DecimalMin(value = "-90.0", message = "latitude must be >= -90")
            @DecimalMax(value = "90.0", message = "latitude must be <= 90")
            Double deliveryLatitude,

            @JsonProperty("delivery_longitude") @JsonAlias({"deliveryLongitude", "lon", "lng", "longitude"})
            @NotNull(message = "delivery_longitude is required")
            @DecimalMin(value = "-180.0", message = "longitude must be >= -180")
            @DecimalMax(value = "180.0", message = "longitude must be <= 180")
            Double deliveryLongitude,

            @JsonProperty("items_summary") @JsonAlias({"itemsSummary", "items"})
            String itemsSummary
    ) {}

    public record UpdateOrderStatusRequest(
            @NotNull(message = "status is required")
            OrderStatus status,
            String reason
    ) {}

    public record OrderResponse(
            String id,
            @JsonProperty("customer_id") String customerId,
            @JsonProperty("restaurant_id") String restaurantId,
            @JsonProperty("rider_id") String riderId,
            OrderStatus status,
            @JsonProperty("payment_status") PaymentStatus paymentStatus,
            BigDecimal amount,
            @JsonProperty("delivery_latitude") double deliveryLatitude,
            @JsonProperty("delivery_longitude") double deliveryLongitude,
            @JsonProperty("items_summary") String itemsSummary,
            @JsonProperty("estimated_prep_minutes") int estimatedPrepMinutes,
            @JsonProperty("batch_group_id") String batchGroupId,
            @JsonProperty("cancel_reason") String cancelReason,
            @JsonProperty("created_at") Instant createdAt,
            @JsonProperty("accepted_at") Instant acceptedAt,
            @JsonProperty("ready_at") Instant readyAt,
            @JsonProperty("assigned_at") Instant assignedAt,
            @JsonProperty("picked_up_at") Instant pickedUpAt,
            @JsonProperty("delivered_at") Instant deliveredAt,
            @JsonProperty("cancelled_at") Instant cancelledAt,
            @JsonProperty("paid_at") Instant paidAt
    ) {}
}
