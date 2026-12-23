package com.tomato.live.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tomato.live.entity.OrderStatus;
import com.tomato.live.entity.PaymentStatus;

import java.time.Instant;

public record TrackingSnapshot(
        @JsonProperty("order_id") String orderId,
        OrderStatus status,
        @JsonProperty("payment_status") PaymentStatus paymentStatus,
        @JsonProperty("rider_id") String riderId,
        @JsonProperty("rider_latitude") Double riderLatitude,
        @JsonProperty("rider_longitude") Double riderLongitude,
        @JsonProperty("eta_minutes") Integer etaMinutes,
        @JsonProperty("eta_note") String etaNote,
        Instant timestamp
) {}
