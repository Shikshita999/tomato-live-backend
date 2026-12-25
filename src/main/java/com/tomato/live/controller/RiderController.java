package com.tomato.live.controller;

import com.tomato.live.dto.RiderDtos.*;
import com.tomato.live.entity.Rider;
import com.tomato.live.security.CustomUserDetails;
import com.tomato.live.service.RiderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/riders")
@Tag(name = "Riders", description = "Rider 5-second location pings, active offers, and atomic offer acceptance")
public class RiderController {

    private final RiderService riderService;

    public RiderController(RiderService riderService) {
        this.riderService = riderService;
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get rider profile, online status, capacity, and active order count")
    public ResponseEntity<Rider> getRiderProfile(
            @PathVariable("id") String id,
            @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(riderService.getRiderProfile(id, user));
    }

    @PostMapping("/{id}/location")
    @Operation(summary = "Update rider's latest latitude/longitude and mark rider ONLINE")
    public ResponseEntity<RiderLocationResponse> updateLocation(
            @PathVariable("id") String id,
            @Valid @RequestBody RiderLocationRequest request,
            @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(riderService.updateLocation(id, request, user));
    }

    @GetMapping("/{id}/offers")
    @Operation(summary = "Get active pending delivery offers for a rider")
    public ResponseEntity<RiderOffersResponse> getOffers(
            @PathVariable("id") String id,
            @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(riderService.getPendingOffers(id, user));
    }

    @PostMapping("/{id}/offers/{offerId}/accept")
    @Operation(summary = "Accept a delivery offer within the 30-second timeout")
    public ResponseEntity<OfferAcceptResponse> acceptOffer(
            @PathVariable("id") String id,
            @PathVariable("offerId") String offerId,
            @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(riderService.acceptOffer(id, offerId, user));
    }

    @PostMapping("/{id}/offers/{offerId}/reject")
    @Operation(summary = "Reject a delivery offer and re-trigger dispatch for the next rider")
    public ResponseEntity<Void> rejectOffer(
            @PathVariable("id") String id,
            @PathVariable("offerId") String offerId,
            @AuthenticationPrincipal CustomUserDetails user) {
        riderService.rejectOffer(id, offerId, user);
        return ResponseEntity.noContent().build();
    }
}
