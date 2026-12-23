package com.tomato.live.tracking;

import com.tomato.live.dispatch.RiderGeoStore;
import com.tomato.live.dto.TrackingSnapshot;
import com.tomato.live.entity.Order;
import com.tomato.live.entity.OrderStatus;
import com.tomato.live.entity.Restaurant;
import com.tomato.live.entity.Rider;
import com.tomato.live.exception.ResourceNotFoundException;
import com.tomato.live.repository.OrderRepository;
import com.tomato.live.repository.RestaurantRepository;
import com.tomato.live.repository.RiderRepository;
import com.tomato.live.util.GeoUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Manages Server-Sent Events (SSE) subscriptions for real-time order tracking and ETA computation.
 */
@Service
public class TrackingService {

    private static final Logger log = LoggerFactory.getLogger(TrackingService.class);

    private final ConcurrentHashMap<String, CopyOnWriteArrayList<SseEmitter>> emittersByOrder = new ConcurrentHashMap<>();
    private final OrderRepository orderRepository;
    private final RestaurantRepository restaurantRepository;
    private final RiderRepository riderRepository;
    private final RiderGeoStore riderGeoStore;
    private final long sseTimeoutMs;

    public TrackingService(OrderRepository orderRepository,
                           RestaurantRepository restaurantRepository,
                           RiderRepository riderRepository,
                           RiderGeoStore riderGeoStore,
                           @Value("${app.tracking.sse-timeout-ms:120000}") long sseTimeoutMs) {
        this.orderRepository = orderRepository;
        this.restaurantRepository = restaurantRepository;
        this.riderRepository = riderRepository;
        this.riderGeoStore = riderGeoStore;
        this.sseTimeoutMs = sseTimeoutMs;
    }

    public SseEmitter subscribe(String orderId) {
        TrackingSnapshot initial = buildSnapshot(orderId);
        SseEmitter emitter = new SseEmitter(sseTimeoutMs);
        CopyOnWriteArrayList<SseEmitter> list = emittersByOrder.computeIfAbsent(orderId, k -> new CopyOnWriteArrayList<>());
        list.add(emitter);

        emitter.onCompletion(() -> removeEmitter(orderId, emitter));
        emitter.onTimeout(() -> removeEmitter(orderId, emitter));
        emitter.onError(ex -> removeEmitter(orderId, emitter));

        try {
            emitter.send(SseEmitter.event().name("tracking").data(initial));
        } catch (IOException ex) {
            removeEmitter(orderId, emitter);
            emitter.completeWithError(ex);
        }
        return emitter;
    }

    public TrackingSnapshot buildSnapshot(String orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
        Restaurant restaurant = restaurantRepository.findById(order.getRestaurantId()).orElse(null);

        Double riderLat = null;
        Double riderLon = null;
        if (order.getRiderId() != null) {
            Optional<RiderGeoStore.GeoPoint> geoPoint = riderGeoStore.getRiderLocation(order.getRiderId());
            if (geoPoint.isPresent()) {
                riderLat = geoPoint.get().latitude();
                riderLon = geoPoint.get().longitude();
            } else {
                Rider rider = riderRepository.findById(order.getRiderId()).orElse(null);
                if (rider != null) {
                    riderLat = rider.getLatitude();
                    riderLon = rider.getLongitude();
                }
            }
        }

        EtaResult eta = calculateEta(order, restaurant, riderLat, riderLon);
        return new TrackingSnapshot(
                order.getId(),
                order.getStatus(),
                order.getPaymentStatus(),
                order.getRiderId(),
                riderLat,
                riderLon,
                eta.minutes(),
                eta.note(),
                Instant.now()
        );
    }

    public void publishOrderUpdate(String orderId) {
        CopyOnWriteArrayList<SseEmitter> emitters = emittersByOrder.get(orderId);
        if (emitters == null || emitters.isEmpty()) {
            return;
        }
        try {
            TrackingSnapshot snapshot = buildSnapshot(orderId);
            for (SseEmitter emitter : emitters) {
                try {
                    emitter.send(SseEmitter.event().name("tracking").data(snapshot));
                } catch (IOException ex) {
                    removeEmitter(orderId, emitter);
                }
            }
        } catch (Exception ex) {
            log.debug("Failed to publish tracking snapshot for order {}: {}", orderId, ex.getMessage());
        }
    }

    public void publishRiderLocationForActiveOrders(String riderId) {
        if (emittersByOrder.isEmpty()) {
            return;
        }
        List<Order> activeOrders = orderRepository.findByRiderIdAndStatusIn(
                riderId,
                List.of(OrderStatus.READY, OrderStatus.PICKED_UP)
        );
        for (Order order : activeOrders) {
            publishOrderUpdate(order.getId());
        }
    }

    @Scheduled(fixedDelayString = "${app.tracking.heartbeat-interval-ms:5000}")
    public void sendHeartbeats() {
        emittersByOrder.forEach((orderId, emitters) -> {
            if (!emitters.isEmpty()) {
                publishOrderUpdate(orderId);
            }
        });
    }

    private void removeEmitter(String orderId, SseEmitter emitter) {
        CopyOnWriteArrayList<SseEmitter> list = emittersByOrder.get(orderId);
        if (list != null) {
            list.remove(emitter);
            if (list.isEmpty()) {
                emittersByOrder.remove(orderId, list);
            }
        }
    }

    public EtaResult calculateEta(Order order, Restaurant restaurant, Double riderLat, Double riderLon) {
        if (order.getStatus() == OrderStatus.DELIVERED) {
            return new EtaResult(0, "Order delivered");
        }
        if (order.getStatus() == OrderStatus.CANCELLED) {
            return new EtaResult(null, "Order cancelled");
        }

        double restToCustKm = restaurant != null
                ? GeoUtils.haversineKm(restaurant.getLatitude(), restaurant.getLongitude(),
                order.getDeliveryLatitude(), order.getDeliveryLongitude())
                : 3.0;
        int restToCustMins = GeoUtils.estimateTravelMinutes(restToCustKm);

        if (order.getStatus() == OrderStatus.PICKED_UP) {
            if (riderLat != null && riderLon != null) {
                double distKm = GeoUtils.haversineKm(riderLat, riderLon, order.getDeliveryLatitude(), order.getDeliveryLongitude());
                return new EtaResult(GeoUtils.estimateTravelMinutes(distKm), "Rider en route to customer");
            }
            return new EtaResult(restToCustMins, "Order picked up; awaiting rider GPS ping");
        }

        if (order.getStatus() == OrderStatus.READY) {
            if (order.getRiderId() != null && riderLat != null && riderLon != null && restaurant != null) {
                double riderToRestKm = GeoUtils.haversineKm(riderLat, riderLon, restaurant.getLatitude(), restaurant.getLongitude());
                int pickupMins = GeoUtils.estimateTravelMinutes(riderToRestKm);
                return new EtaResult(pickupMins + restToCustMins, "Rider heading to restaurant for pickup");
            }
            return new EtaResult(restToCustMins + 3, "Order ready; awaiting rider assignment/pickup");
        }

        long elapsedMins = order.getCreatedAt() != null
                ? Math.max(0, Duration.between(order.getCreatedAt(), Instant.now()).toMinutes())
                : 0;
        int remainingPrep = (int) Math.max(2, order.getEstimatedPrepMinutes() - elapsedMins);
        return new EtaResult(remainingPrep + restToCustMins, "Restaurant preparing order");
    }

    public record EtaResult(Integer minutes, String note) {}
}
