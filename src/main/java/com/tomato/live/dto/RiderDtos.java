package com.tomato.live.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.tomato.live.entity.RiderStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;

public class RiderDtos {

    public record RiderLocationRequest(
            @JsonProperty("latitude") @JsonAlias({"lat"})
            @NotNull(message = "latitude is required")
            @DecimalMin(value = "-90.0", message = "latitude must be >= -90")
            @DecimalMax(value = "90.0", message = "latitude must be <= 90")
            Double latitude,

            @JsonProperty("longitude") @JsonAlias({"lon", "lng"})
            @NotNull(message = "longitude is required")
            @DecimalMin(value = "-180.0", message = "longitude must be >= -180")
            @DecimalMax(value = "180.0", message = "longitude must be <= 180")
            Double longitude
    ) {}

    public record RiderLocationResponse(
            @JsonProperty("rider_id") String riderId,
            RiderStatus status,
            double latitude,
            double longitude,
            @JsonProperty("last_location_at") Instant lastLocationAt
    ) {}

    public record RiderOfferItem(
            @JsonProperty("offer_id") String offerId,
            @JsonProperty("order_id") String orderId,
            @JsonProperty("expires_at") Instant expiresAt,
            @JsonProperty("distance_km") Double distanceKm,
            @JsonProperty("batch_bonus") boolean batchBonus
    ) {}

    public record RiderOffersResponse(
            List<RiderOfferItem> offers
    ) {}

    public record OfferAcceptResponse(
            @JsonProperty("offer_id") String offerId,
            @JsonProperty("order_id") String orderId,
            @JsonProperty("rider_id") String riderId,
            String status,
            @JsonProperty("assigned_at") Instant assignedAt
    ) {}
}
