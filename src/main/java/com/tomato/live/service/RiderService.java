package com.tomato.live.service;

import com.tomato.live.dispatch.DispatchQueue;
import com.tomato.live.dispatch.RiderGeoStore;
import com.tomato.live.dto.RiderDtos.*;
import com.tomato.live.entity.*;
import com.tomato.live.exception.*;
import com.tomato.live.repository.DeliveryOfferRepository;
import com.tomato.live.repository.OrderRepository;
import com.tomato.live.repository.RiderRepository;
import com.tomato.live.security.CustomUserDetails;
import com.tomato.live.tracking.TrackingService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.List;

@Service
public class RiderService {

    private final RiderRepository riderRepository;
    private final OrderRepository orderRepository;
    private final DeliveryOfferRepository deliveryOfferRepository;
    private final RiderGeoStore riderGeoStore;
    private final DispatchQueue dispatchQueue;
    private final TrackingService trackingService;

    public RiderService(RiderRepository riderRepository,
                        OrderRepository orderRepository,
                        DeliveryOfferRepository deliveryOfferRepository,
                        RiderGeoStore riderGeoStore,
                        DispatchQueue dispatchQueue,
                        TrackingService trackingService) {
        this.riderRepository = riderRepository;
        this.orderRepository = orderRepository;
        this.deliveryOfferRepository = deliveryOfferRepository;
        this.riderGeoStore = riderGeoStore;
        this.dispatchQueue = dispatchQueue;
        this.trackingService = trackingService;
    }

    @Transactional
    public RiderLocationResponse updateLocation(String riderId, RiderLocationRequest request, CustomUserDetails user) {
        enforceRiderAccess(riderId, user);

        Instant now = Instant.now();
        int updated = riderRepository.updateLocationAndOnline(riderId, request.latitude(), request.longitude(), now);
        if (updated == 0) {
            throw new ResourceNotFoundException("Rider not found: " + riderId);
        }

        riderGeoStore.updateRiderLocation(riderId, request.latitude(), request.longitude());
        afterCommit(() -> trackingService.publishRiderLocationForActiveOrders(riderId));

        return new RiderLocationResponse(riderId, RiderStatus.ONLINE, request.latitude(), request.longitude(), now);
    }

    @Transactional(readOnly = true)
    public Rider getRiderProfile(String riderId, CustomUserDetails user) {
        enforceRiderAccess(riderId, user);
        return riderRepository.findById(riderId)
                .orElseThrow(() -> new ResourceNotFoundException("Rider not found: " + riderId));
    }

    @Transactional(readOnly = true)
    public RiderOffersResponse getPendingOffers(String riderId, CustomUserDetails user) {
        enforceRiderAccess(riderId, user);
        if (!riderRepository.existsById(riderId)) {
            throw new ResourceNotFoundException("Rider not found: " + riderId);
        }
        Instant now = Instant.now();
        List<RiderOfferItem> items = deliveryOfferRepository
                .findByRiderIdAndStatusAndExpiresAtAfter(riderId, OfferStatus.PENDING, now)
                .stream()
                .map(o -> new RiderOfferItem(o.getId(), o.getOrderId(), o.getExpiresAt(), o.getDistanceKm(), o.isBatchBonus()))
                .toList();
        return new RiderOffersResponse(items);
    }

    @Transactional(noRollbackFor = OfferExpiredException.class)
    public OfferAcceptResponse acceptOffer(String riderId, String offerId, CustomUserDetails user) {
        enforceRiderAccess(riderId, user);

        // Read offer without lock first to determine orderId, then acquire locks in canonical order:
        // Order -> DeliveryOffer -> Rider (prevents AB-BA deadlocks during concurrent accept races).
        DeliveryOffer offerMeta = deliveryOfferRepository.findById(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("Offer not found: " + offerId));

        if (!offerMeta.getRiderId().equals(riderId)) {
            throw new ForbiddenException("Offer does not belong to rider " + riderId);
        }

        Order order = orderRepository.findByIdForUpdate(offerMeta.getOrderId())
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + offerMeta.getOrderId()));

        DeliveryOffer offer = deliveryOfferRepository.findByIdForUpdate(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("Offer not found: " + offerId));

        Instant now = Instant.now();
        if (offer.getStatus() == OfferStatus.EXPIRED || !offer.getExpiresAt().isAfter(now)) {
            if (offer.getStatus() == OfferStatus.PENDING) {
                offer.setStatus(OfferStatus.EXPIRED);
                offer.setRespondedAt(now);
                deliveryOfferRepository.save(offer);
                afterCommit(() -> dispatchQueue.enqueue(offer.getOrderId()));
            }
            throw new OfferExpiredException("Offer " + offerId + " expired at " + offer.getExpiresAt());
        }

        if (offer.getStatus() != OfferStatus.PENDING) {
            throw new ConflictException("OFFER_NOT_PENDING", "Offer " + offerId + " is already " + offer.getStatus());
        }

        if (order.getStatus() != OrderStatus.READY) {
            offer.setStatus(OfferStatus.CANCELLED);
            offer.setRespondedAt(now);
            deliveryOfferRepository.save(offer);
            throw new ConflictException("ORDER_NOT_READY", "Order " + order.getId() + " is in state " + order.getStatus());
        }

        if (order.getRiderId() != null) {
            offer.setStatus(OfferStatus.CANCELLED);
            offer.setRespondedAt(now);
            deliveryOfferRepository.save(offer);
            throw new ConflictException("ORDER_ALREADY_ASSIGNED", "Order " + order.getId() + " is already assigned to another rider");
        }

        Rider rider = riderRepository.findByIdForUpdate(riderId)
                .orElseThrow(() -> new ResourceNotFoundException("Rider not found: " + riderId));

        if (rider.getStatus() != RiderStatus.ONLINE) {
            throw new ConflictException("RIDER_OFFLINE", "Rider " + riderId + " is OFFLINE");
        }

        int updated = riderRepository.incrementActiveOrdersIfCapacityAvailable(riderId);
        if (updated == 0) {
            throw new ConflictException("RIDER_CAPACITY_EXCEEDED", "Rider " + riderId + " has reached max capacity " + rider.getCapacity());
        }

        offer.setStatus(OfferStatus.ACCEPTED);
        offer.setRespondedAt(now);
        deliveryOfferRepository.save(offer);

        deliveryOfferRepository.cancelOtherPendingOffers(order.getId(), offer.getId(), now);

        order.setRiderId(riderId);
        order.setAssignedAt(now);
        orderRepository.save(order);

        afterCommit(() -> trackingService.publishOrderUpdate(order.getId()));

        return new OfferAcceptResponse(offer.getId(), order.getId(), riderId, "ACCEPTED", now);
    }

    @Transactional
    public void rejectOffer(String riderId, String offerId, CustomUserDetails user) {
        enforceRiderAccess(riderId, user);
        DeliveryOffer offer = deliveryOfferRepository.findByIdForUpdate(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("Offer not found: " + offerId));
        if (!offer.getRiderId().equals(riderId)) {
            throw new ForbiddenException("Offer does not belong to rider " + riderId);
        }
        if (offer.getStatus() == OfferStatus.PENDING) {
            offer.setStatus(OfferStatus.REJECTED);
            offer.setRespondedAt(Instant.now());
            deliveryOfferRepository.save(offer);
            afterCommit(() -> dispatchQueue.enqueue(offer.getOrderId()));
        }
    }

    private void enforceRiderAccess(String riderId, CustomUserDetails user) {
        if (user == null || user.getRole() == Role.ADMIN) {
            return;
        }
        if (user.getRole() != Role.RIDER) {
            throw new ForbiddenException("Only RIDER or ADMIN can access rider resources");
        }
        if (user.getActorId() != null && !user.getActorId().equals(riderId)) {
            throw new ForbiddenException("Rider cannot act on behalf of another rider: " + riderId);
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
}
