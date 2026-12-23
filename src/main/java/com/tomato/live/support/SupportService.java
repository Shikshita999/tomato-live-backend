package com.tomato.live.support;

import com.tomato.live.dispatch.RiderGeoStore;
import com.tomato.live.dto.SupportDtos.*;
import com.tomato.live.entity.*;
import com.tomato.live.exception.ResourceNotFoundException;
import com.tomato.live.repository.*;
import com.tomato.live.tracking.TrackingService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Grounded rule-based AI Support service backed strictly by live database and GEO state.
 * Never invents order status, rider coordinates, or ETA.
 */
@Service
public class SupportService {

    private final OrderRepository orderRepository;
    private final RestaurantRepository restaurantRepository;
    private final RiderRepository riderRepository;
    private final DeliveryOfferRepository deliveryOfferRepository;
    private final RiderGeoStore riderGeoStore;
    private final TrackingService trackingService;

    public SupportService(OrderRepository orderRepository,
                          RestaurantRepository restaurantRepository,
                          RiderRepository riderRepository,
                          DeliveryOfferRepository deliveryOfferRepository,
                          RiderGeoStore riderGeoStore,
                          TrackingService trackingService) {
        this.orderRepository = orderRepository;
        this.restaurantRepository = restaurantRepository;
        this.riderRepository = riderRepository;
        this.deliveryOfferRepository = deliveryOfferRepository;
        this.riderGeoStore = riderGeoStore;
        this.trackingService = trackingService;
    }

    @Transactional(readOnly = true)
    public SupportAskResponse ask(SupportAskRequest request) {
        Order order = orderRepository.findById(request.orderId())
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + request.orderId()));
        Restaurant restaurant = restaurantRepository.findById(order.getRestaurantId()).orElse(null);

        RiderLocationView riderLocation = null;
        if (order.getRiderId() != null) {
            Optional<RiderGeoStore.GeoPoint> geo = riderGeoStore.getRiderLocation(order.getRiderId());
            if (geo.isPresent()) {
                riderLocation = new RiderLocationView(geo.get().latitude(), geo.get().longitude());
            } else {
                Rider rider = riderRepository.findById(order.getRiderId()).orElse(null);
                if (rider != null && rider.getLatitude() != null && rider.getLongitude() != null) {
                    riderLocation = new RiderLocationView(rider.getLatitude(), rider.getLongitude());
                }
            }
        }

        TrackingService.EtaResult eta = trackingService.calculateEta(
                order,
                restaurant,
                riderLocation != null ? riderLocation.latitude() : null,
                riderLocation != null ? riderLocation.longitude() : null
        );

        DelayReason delayReason = classifyDelayReason(order);
        String answer = buildGroundedAnswer(request.question(), order, restaurant, riderLocation, eta.minutes(), delayReason);

        return new SupportAskResponse(
                order.getId(),
                order.getStatus().name(),
                order.getPaymentStatus().name(),
                delayReason,
                answer,
                order.getRiderId(),
                riderLocation,
                eta.minutes()
        );
    }

    DelayReason classifyDelayReason(Order order) {
        Instant now = Instant.now();
        return switch (order.getStatus()) {
            case CANCELLED -> DelayReason.CANCELLED;
            case DELIVERED -> DelayReason.DELIVERED;
            case PLACED -> {
                if (order.getPaymentStatus() != PaymentStatus.PAID) {
                    yield DelayReason.PAYMENT_PENDING;
                }
                long minsSincePlaced = Duration.between(order.getCreatedAt(), now).toMinutes();
                yield minsSincePlaced > Math.max(5, order.getEstimatedPrepMinutes())
                        ? DelayReason.RESTAURANT_DELAY
                        : DelayReason.ON_TIME;
            }
            case ACCEPTED -> {
                long minsInPrep = Duration.between(order.getCreatedAt(), now).toMinutes();
                yield minsInPrep > order.getEstimatedPrepMinutes()
                        ? DelayReason.RESTAURANT_DELAY
                        : DelayReason.ON_TIME;
            }
            case READY -> {
                if (order.getRiderId() == null) {
                    List<DeliveryOffer> offers = deliveryOfferRepository.findByOrderId(order.getId());
                    boolean waitingOrNoRider = offers.isEmpty() || offers.stream().noneMatch(o -> o.getStatus() == OfferStatus.ACCEPTED);
                    if (waitingOrNoRider) {
                        yield DelayReason.RIDER_UNAVAILABLE;
                    }
                }
                yield DelayReason.ON_TIME;
            }
            case PICKED_UP -> {
                if (order.getPickedUpAt() != null && Duration.between(order.getPickedUpAt(), now).toMinutes() > 20) {
                    yield DelayReason.TRAFFIC_DELAY;
                }
                yield DelayReason.ON_TIME;
            }
        };
    }

    private String buildGroundedAnswer(String question,
                                       Order order,
                                       Restaurant restaurant,
                                       RiderLocationView riderLocation,
                                       Integer etaMinutes,
                                       DelayReason delayReason) {
        String restName = restaurant != null ? restaurant.getName() : order.getRestaurantId();
        String q = question.toLowerCase();

        if (q.contains("late") || q.contains("delay") || q.contains("why")) {
            return switch (delayReason) {
                case PAYMENT_PENDING -> String.format(
                        "Order %s is currently %s at %s because payment is %s. Once payment succeeds, preparation proceeds normally.",
                        order.getId(), order.getStatus(), restName, order.getPaymentStatus());
                case RESTAURANT_DELAY -> String.format(
                        "Order %s is currently %s at %s and has exceeded its %d-minute preparation window (reason: RESTAURANT_DELAY). Current ETA is %s minutes.",
                        order.getId(), order.getStatus(), restName, order.getEstimatedPrepMinutes(), etaMinutes != null ? etaMinutes : "unknown");
                case RIDER_UNAVAILABLE -> String.format(
                        "Order %s is READY at %s and awaiting rider assignment (reason: RIDER_UNAVAILABLE). Dispatch is actively searching for nearby riders.",
                        order.getId(), restName);
                case TRAFFIC_DELAY -> String.format(
                        "Order %s was picked up by rider %s and is experiencing transit delay (reason: TRAFFIC_DELAY). Current ETA is %s minutes.",
                        order.getId(), order.getRiderId(), etaMinutes != null ? etaMinutes : "unknown");
                case DELIVERED -> String.format("Order %s has already been DELIVERED.", order.getId());
                case CANCELLED -> String.format("Order %s was CANCELLED (%s).",
                        order.getId(), order.getCancelReason() != null ? order.getCancelReason() : "no reason provided");
                case ON_TIME -> String.format(
                        "Order %s is currently %s and progressing on schedule (ON_TIME). Estimated delivery in %s minutes.",
                        order.getId(), order.getStatus(), etaMinutes != null ? etaMinutes : "unknown");
            };
        }

        // Default: "Where is my order?" / status inquiry
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("Order %s from %s is currently %s (payment: %s).",
                order.getId(), restName, order.getStatus(), order.getPaymentStatus()));
        if (order.getRiderId() != null) {
            sb.append(String.format(" Assigned rider: %s.", order.getRiderId()));
            if (riderLocation != null) {
                sb.append(String.format(" Rider coordinates: (%.5f, %.5f).", riderLocation.latitude(), riderLocation.longitude()));
            }
        } else {
            sb.append(" No rider assigned yet.");
        }
        if (etaMinutes != null) {
            sb.append(String.format(" Estimated arrival: %d minutes.", etaMinutes));
        }
        return sb.toString();
    }
}
