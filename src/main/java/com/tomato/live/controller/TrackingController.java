package com.tomato.live.controller;

import com.tomato.live.dto.TrackingSnapshot;
import com.tomato.live.security.CustomUserDetails;
import com.tomato.live.service.OrderService;
import com.tomato.live.tracking.TrackingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/orders")
@Tag(name = "Live Tracking", description = "Real-time Server-Sent Events (SSE) order tracking")
public class TrackingController {

    private final TrackingService trackingService;
    private final OrderService orderService;

    public TrackingController(TrackingService trackingService, OrderService orderService) {
        this.trackingService = trackingService;
        this.orderService = orderService;
    }

    @GetMapping(value = "/{id}/track", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Stream live order status, rider coordinates, and ETA over SSE")
    public SseEmitter trackOrder(@PathVariable("id") String id,
                                 @AuthenticationPrincipal CustomUserDetails user) {
        orderService.getOrder(id, user);
        return trackingService.subscribe(id);
    }

    @GetMapping("/{id}/track/snapshot")
    @Operation(summary = "Fetch a single live tracking snapshot for an order")
    public ResponseEntity<TrackingSnapshot> trackSnapshot(@PathVariable("id") String id,
                                                          @AuthenticationPrincipal CustomUserDetails user) {
        orderService.getOrder(id, user);
        return ResponseEntity.ok(trackingService.buildSnapshot(id));
    }
}
