package com.tomato.live.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public class PaymentWebhookDto {

    public record PaymentData(
            @JsonProperty("order_id") @JsonAlias({"orderId"})
            @NotBlank(message = "data.order_id is required")
            String orderId,

            @NotNull(message = "data.amount is required")
            @Positive(message = "data.amount must be positive")
            BigDecimal amount
    ) {}

    public record PaymentWebhookRequest(
            @NotBlank(message = "event id is required")
            String id,

            @NotBlank(message = "event type is required")
            String type,

            @NotNull(message = "data is required")
            @Valid
            PaymentData data
    ) {}

    public record PaymentWebhookResponse(
            @JsonProperty("event_id") String eventId,
            @JsonProperty("order_id") String orderId,
            String status,
            boolean duplicate
    ) {}
}
