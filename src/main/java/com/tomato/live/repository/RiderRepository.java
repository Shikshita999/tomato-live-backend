package com.tomato.live.repository;

import com.tomato.live.entity.Rider;
import com.tomato.live.entity.RiderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface RiderRepository extends JpaRepository<Rider, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Rider r WHERE r.id = :id")
    Optional<Rider> findByIdForUpdate(@Param("id") String id);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE Rider r SET r.latitude = :lat, r.longitude = :lon, r.lastLocationAt = :now, r.status = com.tomato.live.entity.RiderStatus.ONLINE WHERE r.id = :id")
    int updateLocationAndOnline(@Param("id") String id,
                                @Param("lat") double lat,
                                @Param("lon") double lon,
                                @Param("now") Instant now);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE Rider r SET r.activeOrdersCount = r.activeOrdersCount + 1 WHERE r.id = :id AND r.status = com.tomato.live.entity.RiderStatus.ONLINE AND r.activeOrdersCount < r.capacity")
    int incrementActiveOrdersIfCapacityAvailable(@Param("id") String id);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE Rider r SET r.activeOrdersCount = CASE WHEN r.activeOrdersCount > 0 THEN r.activeOrdersCount - 1 ELSE 0 END WHERE r.id = :id")
    int decrementActiveOrders(@Param("id") String id);

    @Query("SELECT r FROM Rider r WHERE r.status = :status AND (r.lastLocationAt IS NULL OR r.lastLocationAt < :cutoff)")
    List<Rider> findInactiveRiders(@Param("status") RiderStatus status, @Param("cutoff") Instant cutoff);

    long countByStatusAndActiveOrdersCountLessThan(RiderStatus status, int maxOrders);

    @Query("SELECT COUNT(r) FROM Rider r WHERE r.status = com.tomato.live.entity.RiderStatus.ONLINE AND r.activeOrdersCount < r.capacity")
    long countAvailableOnlineRiders();
}
