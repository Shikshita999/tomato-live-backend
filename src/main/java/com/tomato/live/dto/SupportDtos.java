package com.tomato.live.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;

public class SupportDtos {

    public enum DelayReason {
        ON_TIME,
        RESTAURANT_DELAY,
        RIDER_UNAVAILABLE,
        PAYMENT_PENDING,
        TRAFFIC_DELAY,
        DELIVERED,
        CANCELLED
    }

    public record SupportAskRequest(
            @JsonProperty("order_id") @JsonAlias({"orderId"})
            @NotBlank(message = "order_id is required")
            String orderId,

            @NotBlank(message = "question is required")
            String question
    ) {}

    public record RiderLocationView(
            double latitude,
            double longitude
    ) {}

    public record SupportAskResponse(
            @JsonProperty("order_id") String orderId,
            String status,
            @JsonProperty("payment_status") String paymentStatus,
            @JsonProperty("delay_reason") DelayReason delayReason,
            String answer,
            @JsonProperty("rider_id") String riderId,
            @JsonProperty("rider_location") RiderLocationView riderLocation,
            @JsonProperty("eta_minutes") Integer etaMinutes
    ) {}
}
