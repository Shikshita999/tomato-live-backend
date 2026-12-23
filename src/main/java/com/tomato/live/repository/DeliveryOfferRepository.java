package com.tomato.live.repository;

import com.tomato.live.entity.DeliveryOffer;
import com.tomato.live.entity.OfferStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface DeliveryOfferRepository extends JpaRepository<DeliveryOffer, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM DeliveryOffer o WHERE o.id = :id")
    Optional<DeliveryOffer> findByIdForUpdate(@Param("id") String id);

    List<DeliveryOffer> findByRiderIdAndStatusAndExpiresAtAfter(String riderId, OfferStatus status, Instant now);

    long countByRiderIdAndStatusAndExpiresAtAfter(String riderId, OfferStatus status, Instant now);

    List<DeliveryOffer> findByOrderId(String orderId);

    boolean existsByOrderIdAndStatusIn(String orderId, List<OfferStatus> statuses);

    @Query("SELECT o.riderId FROM DeliveryOffer o WHERE o.orderId = :orderId")
    List<String> findOfferedRiderIdsByOrderId(@Param("orderId") String orderId);

    @Query("SELECT o FROM DeliveryOffer o WHERE o.status = :status AND o.expiresAt <= :now")
    List<DeliveryOffer> findExpiredOffers(@Param("status") OfferStatus status, @Param("now") Instant now);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE DeliveryOffer o SET o.status = com.tomato.live.entity.OfferStatus.CANCELLED, o.respondedAt = :now WHERE o.orderId = :orderId AND o.status = com.tomato.live.entity.OfferStatus.PENDING AND o.id <> :acceptedOfferId")
    int cancelOtherPendingOffers(@Param("orderId") String orderId,
                                 @Param("acceptedOfferId") String acceptedOfferId,
                                 @Param("now") Instant now);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE DeliveryOffer o SET o.status = com.tomato.live.entity.OfferStatus.CANCELLED, o.respondedAt = :now WHERE o.orderId = :orderId AND o.status = com.tomato.live.entity.OfferStatus.PENDING")
    int cancelAllPendingOffersForOrder(@Param("orderId") String orderId, @Param("now") Instant now);
}
