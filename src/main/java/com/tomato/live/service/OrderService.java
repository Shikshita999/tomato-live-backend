package com.tomato.live.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.live.dispatch.DispatchQueue;
import com.tomato.live.dto.OrderDtos.CreateOrderRequest;
import com.tomato.live.dto.OrderDtos.OrderResponse;
import com.tomato.live.dto.OrderDtos.UpdateOrderStatusRequest;
import com.tomato.live.entity.*;
import com.tomato.live.exception.BadRequestException;
import com.tomato.live.exception.ConflictException;
import com.tomato.live.exception.ForbiddenException;
import com.tomato.live.exception.InvalidStateTransitionException;
import com.tomato.live.exception.ResourceNotFoundException;
import com.tomato.live.repository.*;
import com.tomato.live.security.CustomUserDetails;
import com.tomato.live.tracking.TrackingService;
import com.tomato.live.util.HashUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class OrderService {

    private static final String CREATE_ORDER_ENDPOINT = "POST:/api/orders";

    private final OrderRepository orderRepository;
    private final CustomerRepository customerRepository;
    private final RestaurantRepository restaurantRepository;
    private final RiderRepository riderRepository;
    private final DeliveryOfferRepository deliveryOfferRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final DispatchQueue dispatchQueue;
    private final TrackingService trackingService;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

    public OrderService(OrderRepository orderRepository,
                        CustomerRepository customerRepository,
                        RestaurantRepository restaurantRepository,
                        RiderRepository riderRepository,
                        DeliveryOfferRepository deliveryOfferRepository,
                        IdempotencyRecordRepository idempotencyRecordRepository,
                        OrderStatusHistoryRepository historyRepository,
                        DispatchQueue dispatchQueue,
                        TrackingService trackingService,
                        ObjectMapper objectMapper,
                        PlatformTransactionManager transactionManager) {
        this.orderRepository = orderRepository;
        this.customerRepository = customerRepository;
        this.restaurantRepository = restaurantRepository;
        this.riderRepository = riderRepository;
        this.deliveryOfferRepository = deliveryOfferRepository;
        this.idempotencyRecordRepository = idempotencyRecordRepository;
        this.historyRepository = historyRepository;
        this.dispatchQueue = dispatchQueue;
        this.trackingService = trackingService;
        this.objectMapper = objectMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public CreateOrderResult createOrder(String idempotencyKey, CreateOrderRequest request, CustomUserDetails user) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new BadRequestException("MISSING_IDEMPOTENCY_KEY", "Idempotency-Key header is required");
        }

        if (user != null && user.getRole() == Role.CUSTOMER && user.getActorId() != null
                && !user.getActorId().equals(request.customerId())) {
            throw new ForbiddenException("Customer can only place orders for their own customer_id");
        }

        String requestHash = HashUtils.sha256(
                request.customerId() + "|" + request.restaurantId() + "|"
                        + request.amount().stripTrailingZeros().toPlainString() + "|"
                        + request.deliveryLatitude() + "|" + request.deliveryLongitude() + "|"
                        + (request.itemsSummary() != null ? request.itemsSummary() : "")
        );

        Optional<IdempotencyRecord> existing = idempotencyRecordRepository
                .findByIdempotencyKeyAndEndpoint(idempotencyKey, CREATE_ORDER_ENDPOINT);
        if (existing.isPresent()) {
            return replayIdempotentResponse(existing.get(), requestHash);
        }

        try {
            OrderResponse created = transactionTemplate.execute(status -> {
                Customer customer = customerRepository.findById(request.customerId())
                        .orElseThrow(() -> new ResourceNotFoundException("Customer not found: " + request.customerId()));
                Restaurant restaurant = restaurantRepository.findById(request.restaurantId())
                        .orElseThrow(() -> new ResourceNotFoundException("Restaurant not found: " + request.restaurantId()));

                Order order = new Order();
                order.setCustomerId(customer.getId());
                order.setRestaurantId(restaurant.getId());
                order.setStatus(OrderStatus.PLACED);
                order.setPaymentStatus(PaymentStatus.PENDING);
                order.setAmount(request.amount());
                order.setDeliveryLatitude(request.deliveryLatitude());
                order.setDeliveryLongitude(request.deliveryLongitude());
                order.setItemsSummary(request.itemsSummary());
                order.setEstimatedPrepMinutes(restaurant.getAvgPrepMinutes());
                order.setCreatedAt(Instant.now());

                Order saved = orderRepository.save(order);
                historyRepository.save(new OrderStatusHistory(
                        saved.getId(), null, OrderStatus.PLACED,
                        user != null ? user.getUsername() : "system",
                        "Order created"
                ));

                OrderResponse response = toResponse(saved);
                try {
                    String json = objectMapper.writeValueAsString(response);
                    idempotencyRecordRepository.save(new IdempotencyRecord(
                            idempotencyKey, CREATE_ORDER_ENDPOINT, requestHash, 201, json
                    ));
                } catch (Exception e) {
                    throw new IllegalStateException("Failed to serialize order response", e);
                }
                return response;
            });
            return new CreateOrderResult(created, false);
        } catch (DataIntegrityViolationException ex) {
            IdempotencyRecord raceWinner = idempotencyRecordRepository
                    .findByIdempotencyKeyAndEndpoint(idempotencyKey, CREATE_ORDER_ENDPOINT)
                    .orElseThrow(() -> ex);
            return replayIdempotentResponse(raceWinner, requestHash);
        }
    }

    @Transactional
    public OrderResponse updateOrderStatus(String orderId, UpdateOrderStatusRequest request, CustomUserDetails user) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));

        OrderStatus current = order.getStatus();
        OrderStatus target = request.status();

        if (!current.canTransitionTo(target)) {
            throw new InvalidStateTransitionException(
                    "Invalid order transition from " + current + " to " + target +
                            ". Allowed transitions: " + current.allowedNextStates()
            );
        }

        enforceTransitionAuthorization(order, target, user);

        Instant now = Instant.now();
        order.setStatus(target);

        switch (target) {
            case ACCEPTED -> order.setAcceptedAt(now);
            case READY -> {
                order.setReadyAt(now);
                afterCommit(() -> dispatchQueue.enqueue(order.getId()));
            }
            case PICKED_UP -> {
                if (order.getRiderId() == null) {
                    throw new ConflictException("RIDER_NOT_ASSIGNED", "Cannot mark order PICKED_UP before a rider is assigned");
                }
                order.setPickedUpAt(now);
            }
            case DELIVERED -> {
                order.setDeliveredAt(now);
                if (order.getRiderId() != null) {
                    riderRepository.decrementActiveOrders(order.getRiderId());
                }
            }
            case CANCELLED -> {
                order.setCancelledAt(now);
                order.setCancelReason(request.reason() != null ? request.reason() : "Cancelled by " + (user != null ? user.getRole() : "system"));
                deliveryOfferRepository.cancelAllPendingOffersForOrder(order.getId(), now);
                if (order.getRiderId() != null) {
                    riderRepository.decrementActiveOrders(order.getRiderId());
                }
            }
            default -> throw new InvalidStateTransitionException("Unsupported target status: " + target);
        }

        Order saved = orderRepository.save(order);
        historyRepository.save(new OrderStatusHistory(
                saved.getId(),
                current,
                target,
                user != null ? user.getUsername() : "system",
                request.reason()
        ));

        afterCommit(() -> trackingService.publishOrderUpdate(saved.getId()));
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrder(String orderId, CustomUserDetails user) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
        enforceReadAuthorization(order, user);
        return toResponse(order);
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> listOrders(CustomUserDetails user) {
        if (user != null && user.getActorId() != null) {
            return switch (user.getRole()) {
                case CUSTOMER -> orderRepository.findByCustomerIdOrderByCreatedAtDesc(user.getActorId())
                        .stream().map(this::toResponse).toList();
                case RESTAURANT -> orderRepository.findByRestaurantIdOrderByCreatedAtDesc(user.getActorId())
                        .stream().map(this::toResponse).toList();
                case RIDER -> orderRepository.findByRiderIdOrderByCreatedAtDesc(user.getActorId())
                        .stream().map(this::toResponse).toList();
                case ADMIN -> orderRepository.findAllByOrderByCreatedAtDesc()
                        .stream().map(this::toResponse).toList();
            };
        }
        return orderRepository.findAllByOrderByCreatedAtDesc().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<OrderStatusHistory> getOrderHistory(String orderId, CustomUserDetails user) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
        enforceReadAuthorization(order, user);
        return historyRepository.findByOrderIdOrderByChangedAtAsc(orderId);
    }

    private CreateOrderResult replayIdempotentResponse(IdempotencyRecord record, String requestHash) {
        if (!record.getRequestHash().equals(requestHash)) {
            throw new ConflictException(
                    "IDEMPOTENCY_KEY_CONFLICT",
                    "Idempotency-Key was already used with a different request payload"
            );
        }
        try {
            OrderResponse response = objectMapper.readValue(record.getResponseBody(), OrderResponse.class);
            return new CreateOrderResult(response, true);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to deserialize idempotent response", e);
        }
    }

    private void enforceTransitionAuthorization(Order order, OrderStatus target, CustomUserDetails user) {
        if (user == null || user.getRole() == Role.ADMIN) {
            return;
        }
        switch (target) {
            case ACCEPTED, READY -> {
                if (user.getRole() != Role.RESTAURANT) {
                    throw new ForbiddenException("Only RESTAURANT or ADMIN can transition order to " + target);
                }
                if (user.getActorId() != null && !user.getActorId().equals(order.getRestaurantId())) {
                    throw new ForbiddenException("Restaurant cannot modify orders belonging to another restaurant");
                }
            }
            case PICKED_UP, DELIVERED -> {
                if (user.getRole() != Role.RIDER) {
                    throw new ForbiddenException("Only assigned RIDER or ADMIN can transition order to " + target);
                }
                if (order.getRiderId() == null || (user.getActorId() != null && !user.getActorId().equals(order.getRiderId()))) {
                    throw new ForbiddenException("Only the assigned rider can transition order to " + target);
                }
            }
            case CANCELLED -> {
                if (user.getRole() == Role.CUSTOMER) {
                    if (user.getActorId() != null && !user.getActorId().equals(order.getCustomerId())) {
                        throw new ForbiddenException("Customer can only cancel their own order");
                    }
                } else if (user.getRole() == Role.RESTAURANT) {
                    if (user.getActorId() != null && !user.getActorId().equals(order.getRestaurantId())) {
                        throw new ForbiddenException("Restaurant can only cancel its own orders");
                    }
                } else {
                    throw new ForbiddenException("Role " + user.getRole() + " cannot cancel orders");
                }
            }
            default -> throw new ForbiddenException("Unauthorized state transition");
        }
    }

    private void enforceReadAuthorization(Order order, CustomUserDetails user) {
        if (user == null || user.getRole() == Role.ADMIN) {
            return;
        }
        String actorId = user.getActorId();
        if (actorId == null) {
            return;
        }
        boolean allowed = switch (user.getRole()) {
            case CUSTOMER -> actorId.equals(order.getCustomerId());
            case RESTAURANT -> actorId.equals(order.getRestaurantId());
            case RIDER -> actorId.equals(order.getRiderId());
            case ADMIN -> true;
        };
        if (!allowed) {
            throw new ForbiddenException("You do not have access to view order " + order.getId());
        }
    }

    private void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    public OrderResponse toResponse(Order order) {
        return new OrderResponse(
                order.getId(),
                order.getCustomerId(),
                order.getRestaurantId(),
                order.getRiderId(),
                order.getStatus(),
                order.getPaymentStatus(),
                order.getAmount(),
                order.getDeliveryLatitude(),
                order.getDeliveryLongitude(),
                order.getItemsSummary(),
                order.getEstimatedPrepMinutes(),
                order.getBatchGroupId(),
                order.getCancelReason(),
                order.getCreatedAt(),
                order.getAcceptedAt(),
                order.getReadyAt(),
                order.getAssignedAt(),
                order.getPickedUpAt(),
                order.getDeliveredAt(),
                order.getCancelledAt(),
                order.getPaidAt()
        );
    }

    public record CreateOrderResult(OrderResponse response, boolean duplicate) {}
}
