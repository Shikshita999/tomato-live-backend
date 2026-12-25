package com.tomato.live.controller;

import com.tomato.live.dto.OrderDtos.CreateOrderRequest;
import com.tomato.live.dto.OrderDtos.OrderResponse;
import com.tomato.live.dto.OrderDtos.UpdateOrderStatusRequest;
import com.tomato.live.entity.OrderStatusHistory;
import com.tomato.live.security.CustomUserDetails;
import com.tomato.live.service.OrderService;
import com.tomato.live.service.OrderService.CreateOrderResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
@Tag(name = "Orders", description = "Order creation (idempotent), state transitions, and order queries")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @Operation(summary = "Create a new order with Idempotency-Key header")
    public ResponseEntity<OrderResponse> createOrder(
            @Parameter(description = "Unique idempotency key to prevent duplicate orders", required = true)
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateOrderRequest request,
            @AuthenticationPrincipal CustomUserDetails user) {
        CreateOrderResult result = orderService.createOrder(idempotencyKey, request, user);
        HttpStatus status = result.duplicate() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(result.response());
    }

    @PostMapping("/{id}/status")
    @Operation(summary = "Transition an order through the legal state machine")
    public ResponseEntity<OrderResponse> updateStatus(
            @PathVariable("id") String id,
            @Valid @RequestBody UpdateOrderStatusRequest request,
            @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(orderService.updateOrderStatus(id, request, user));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get order details by ID")
    public ResponseEntity<OrderResponse> getOrder(
            @PathVariable("id") String id,
            @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(orderService.getOrder(id, user));
    }

    @GetMapping
    @Operation(summary = "List orders visible to the authenticated user")
    public ResponseEntity<List<OrderResponse>> listOrders(@AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(orderService.listOrders(user));
    }

    @GetMapping("/{id}/history")
    @Operation(summary = "Get status transition history timeline for an order")
    public ResponseEntity<List<OrderStatusHistory>> getOrderHistory(
            @PathVariable("id") String id,
            @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(orderService.getOrderHistory(id, user));
    }
}
