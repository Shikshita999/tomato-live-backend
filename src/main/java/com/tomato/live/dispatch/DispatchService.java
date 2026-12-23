package com.tomato.live.dispatch;

import com.tomato.live.entity.DeliveryOffer;
import com.tomato.live.entity.OfferStatus;
import com.tomato.live.entity.Order;
import com.tomato.live.entity.OrderStatus;
import com.tomato.live.entity.Restaurant;
import com.tomato.live.entity.Rider;
import com.tomato.live.entity.RiderStatus;
import com.tomato.live.repository.DeliveryOfferRepository;
import com.tomato.live.repository.OrderRepository;
import com.tomato.live.repository.RestaurantRepository;
import com.tomato.live.repository.RiderRepository;
import com.tomato.live.util.GeoUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Core automatic dispatch engine.
 * Runs asynchronously off HTTP threads using database pessimistic locking to guarantee
 * an order can never be assigned or offered concurrently to multiple riders.
 */
@Service
public class DispatchService {

    private static final Logger log = LoggerFactory.getLogger(DispatchService.class);

    private final OrderRepository orderRepository;
    private final RestaurantRepository restaurantRepository;
    private final RiderRepository riderRepository;
    private final DeliveryOfferRepository deliveryOfferRepository;
    private final RiderGeoStore riderGeoStore;

    private final double defaultSearchRadiusKm;
    private final double maxSearchRadiusKm;
    private final long offlineTimeoutSeconds;
    private final long offerTimeoutSeconds;
    private final boolean enableBatching;
    private final boolean enableSurgeAwareness;

    public DispatchService(OrderRepository orderRepository,
                           RestaurantRepository restaurantRepository,
                           RiderRepository riderRepository,
                           DeliveryOfferRepository deliveryOfferRepository,
                           RiderGeoStore riderGeoStore,
                           @Value("${app.geo.default-search-radius-km:5.0}") double defaultSearchRadiusKm,
                           @Value("${app.geo.max-search-radius-km:20.0}") double maxSearchRadiusKm,
                           @Value("${app.geo.rider-offline-timeout-seconds:60}") long offlineTimeoutSeconds,
                           @Value("${app.dispatch.offer-timeout-seconds:30}") long offerTimeoutSeconds,
                           @Value("${app.dispatch.enable-batching:true}") boolean enableBatching,
                           @Value("${app.dispatch.enable-surge-awareness:true}") boolean enableSurgeAwareness) {
        this.orderRepository = orderRepository;
        this.restaurantRepository = restaurantRepository;
        this.riderRepository = riderRepository;
        this.deliveryOfferRepository = deliveryOfferRepository;
        this.riderGeoStore = riderGeoStore;
        this.defaultSearchRadiusKm = defaultSearchRadiusKm;
        this.maxSearchRadiusKm = maxSearchRadiusKm;
        this.offlineTimeoutSeconds = offlineTimeoutSeconds;
        this.offerTimeoutSeconds = offerTimeoutSeconds;
        this.enableBatching = enableBatching;
        this.enableSurgeAwareness = enableSurgeAwareness;
    }

    @Transactional
    public Optional<DeliveryOffer> dispatchOrder(String orderId) {
        Order order = orderRepository.findByIdForUpdate(orderId).orElse(null);
        if (order == null || order.getStatus() != OrderStatus.READY || order.getRiderId() != null) {
            return Optional.empty();
        }

        // Never create a second active offer if one is already pending or accepted
        if (deliveryOfferRepository.existsByOrderIdAndStatusIn(orderId, List.of(OfferStatus.PENDING, OfferStatus.ACCEPTED))) {
            return Optional.empty();
        }

        Restaurant restaurant = restaurantRepository.findById(order.getRestaurantId()).orElse(null);
        if (restaurant == null) {
            return Optional.empty();
        }

        boolean surgeActive = isSurgeActive();
        double searchRadius = surgeActive ? Math.max(defaultSearchRadiusKm * 2.0, defaultSearchRadiusKm) : defaultSearchRadiusKm;

        List<RiderGeoStore.RiderDistance> nearby = riderGeoStore.findNearestRiders(
                restaurant.getLatitude(), restaurant.getLongitude(), searchRadius, 100);

        if (nearby.isEmpty() && searchRadius < maxSearchRadiusKm) {
            nearby = riderGeoStore.findNearestRiders(
                    restaurant.getLatitude(), restaurant.getLongitude(), maxSearchRadiusKm, 100);
        }

        if (nearby.isEmpty()) {
            log.debug("No online riders found within {} km for order {}", maxSearchRadiusKm, orderId);
            return Optional.empty();
        }

        Set<String> previouslyOffered = new HashSet<>(deliveryOfferRepository.findOfferedRiderIdsByOrderId(orderId));
        List<String> candidateIds = nearby.stream()
                .map(RiderGeoStore.RiderDistance::riderId)
                .filter(id -> !previouslyOffered.contains(id))
                .toList();

        if (candidateIds.isEmpty()) {
            log.debug("All nearby riders have already been offered order {}", orderId);
            return Optional.empty();
        }

        Map<String, Double> distanceMap = nearby.stream()
                .collect(Collectors.toMap(RiderGeoStore.RiderDistance::riderId, RiderGeoStore.RiderDistance::distanceKm, (a, b) -> a));

        Map<String, Rider> ridersById = riderRepository.findAllById(candidateIds).stream()
                .collect(Collectors.toMap(Rider::getId, Function.identity()));

        Instant now = Instant.now();
        Instant cutoff = now.minusSeconds(offlineTimeoutSeconds);
        List<ScoredCandidate> scoredCandidates = new ArrayList<>();

        for (String riderId : candidateIds) {
            Rider rider = ridersById.get(riderId);
            if (!isEligible(rider, cutoff)) {
                continue;
            }
            long pendingOffers = deliveryOfferRepository.countByRiderIdAndStatusAndExpiresAtAfter(riderId, OfferStatus.PENDING, now);
            if (rider.getActiveOrdersCount() + pendingOffers >= rider.getCapacity()) {
                continue;
            }
            double distanceKm = distanceMap.getOrDefault(riderId, 0.0);
            boolean batchBonus = false;
            double score = distanceKm;

            if (enableBatching && rider.getActiveOrdersCount() > 0 && rider.getCapacity() >= 2) {
                if (isBatchCompatible(rider.getId(), order)) {
                    score -= 1.5;
                    batchBonus = true;
                }
            }
            if (surgeActive) {
                int remainingCap = rider.getCapacity() - rider.getActiveOrdersCount();
                score -= (remainingCap * 0.25);
            }
            scoredCandidates.add(new ScoredCandidate(riderId, distanceKm, score, batchBonus));
        }

        scoredCandidates.sort(Comparator.comparingDouble(ScoredCandidate::score));

        for (ScoredCandidate candidate : scoredCandidates) {
            Rider lockedRider = riderRepository.findByIdForUpdate(candidate.riderId()).orElse(null);
            if (!isEligible(lockedRider, cutoff)) {
                continue;
            }
            long pendingOffers = deliveryOfferRepository.countByRiderIdAndStatusAndExpiresAtAfter(lockedRider.getId(), OfferStatus.PENDING, now);
            if (lockedRider.getActiveOrdersCount() + pendingOffers >= lockedRider.getCapacity()) {
                continue;
            }

            Instant offerCreatedAt = Instant.now();
            DeliveryOffer offer = new DeliveryOffer();
            offer.setOrderId(orderId);
            offer.setRiderId(lockedRider.getId());
            offer.setStatus(OfferStatus.PENDING);
            offer.setAttemptNumber(previouslyOffered.size() + 1);
            offer.setDistanceKm(Math.round(candidate.distanceKm() * 1000.0) / 1000.0);
            offer.setBatchBonus(candidate.batchBonus());
            offer.setCreatedAt(offerCreatedAt);
            offer.setExpiresAt(offerCreatedAt.plusSeconds(offerTimeoutSeconds));

            DeliveryOffer saved = deliveryOfferRepository.save(offer);
            log.info("Created offer {} for order {} -> rider {} (dist={}km, attempt={}, batchBonus={})",
                    saved.getId(), orderId, lockedRider.getId(), saved.getDistanceKm(),
                    saved.getAttemptNumber(), saved.isBatchBonus());
            return Optional.of(saved);
        }

        return Optional.empty();
    }

    private boolean isEligible(Rider rider, Instant cutoff) {
        return rider != null
                && rider.getStatus() == RiderStatus.ONLINE
                && rider.getLastLocationAt() != null
                && rider.getLastLocationAt().isAfter(cutoff)
                && rider.hasAvailableCapacity();
    }

    private boolean isBatchCompatible(String riderId, Order newOrder) {
        List<Order> activeOrders = orderRepository.findByRiderIdAndStatusIn(
                riderId, List.of(OrderStatus.READY, OrderStatus.PICKED_UP));
        for (Order existing : activeOrders) {
            if (existing.getRestaurantId().equals(newOrder.getRestaurantId())) {
                double dropDistance = GeoUtils.haversineKm(
                        existing.getDeliveryLatitude(), existing.getDeliveryLongitude(),
                        newOrder.getDeliveryLatitude(), newOrder.getDeliveryLongitude()
                );
                if (dropDistance <= 3.0) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isSurgeActive() {
        if (!enableSurgeAwareness) {
            return false;
        }
        long unassignedReady = orderRepository.countByStatusAndRiderIdIsNull(OrderStatus.READY);
        long availableOnline = riderRepository.countAvailableOnlineRiders();
        return availableOnline == 0 || unassignedReady > (availableOnline * 1.5);
    }

    private record ScoredCandidate(String riderId, double distanceKm, double score, boolean batchBonus) {}
}
