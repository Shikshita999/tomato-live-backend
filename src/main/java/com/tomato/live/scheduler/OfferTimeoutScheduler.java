package com.tomato.live.scheduler;

import com.tomato.live.dispatch.DispatchQueue;
import com.tomato.live.entity.DeliveryOffer;
import com.tomato.live.entity.OfferStatus;
import com.tomato.live.entity.Order;
import com.tomato.live.entity.OrderStatus;
import com.tomato.live.repository.DeliveryOfferRepository;
import com.tomato.live.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;

/**
 * Expires unaccepted 30-second rider offers and re-enqueues orders for the next eligible rider.
 * Uses TransactionTemplate so each offer expiration commits BEFORE the order is pushed to DispatchQueue.
 */
@Component
public class OfferTimeoutScheduler {

    private static final Logger log = LoggerFactory.getLogger(OfferTimeoutScheduler.class);

    private final DeliveryOfferRepository deliveryOfferRepository;
    private final OrderRepository orderRepository;
    private final DispatchQueue dispatchQueue;
    private final TransactionTemplate transactionTemplate;

    public OfferTimeoutScheduler(DeliveryOfferRepository deliveryOfferRepository,
                                 OrderRepository orderRepository,
                                 DispatchQueue dispatchQueue,
                                 PlatformTransactionManager transactionManager) {
        this.deliveryOfferRepository = deliveryOfferRepository;
        this.orderRepository = orderRepository;
        this.dispatchQueue = dispatchQueue;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelayString = "${app.scheduler.offer-expiry-check-ms:2000}")
    public void processExpiredOffersAndPendingOrders() {
        Instant now = Instant.now();
        List<DeliveryOffer> expiredOffers = deliveryOfferRepository.findExpiredOffers(OfferStatus.PENDING, now);
        for (DeliveryOffer offer : expiredOffers) {
            String orderIdToRequeue = transactionTemplate.execute(status -> {
                DeliveryOffer locked = deliveryOfferRepository.findByIdForUpdate(offer.getId()).orElse(null);
                if (locked != null && locked.getStatus() == OfferStatus.PENDING && !locked.getExpiresAt().isAfter(now)) {
                    locked.setStatus(OfferStatus.EXPIRED);
                    locked.setRespondedAt(now);
                    deliveryOfferRepository.save(locked);
                    log.info("Offer {} for order {} (rider {}) expired; re-enqueueing",
                            locked.getId(), locked.getOrderId(), locked.getRiderId());
                    return locked.getOrderId();
                }
                return null;
            });
            if (orderIdToRequeue != null) {
                dispatchQueue.enqueue(orderIdToRequeue);
            }
        }

        // Recovery sweep: re-enqueue READY orders with no rider and no active PENDING offer
        List<Order> unassignedReady = orderRepository.findByStatusAndRiderIdIsNull(OrderStatus.READY);
        for (Order order : unassignedReady) {
            if (!deliveryOfferRepository.existsByOrderIdAndStatusIn(order.getId(), List.of(OfferStatus.PENDING, OfferStatus.ACCEPTED))) {
                dispatchQueue.enqueue(order.getId());
            }
        }
    }
}
