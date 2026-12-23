package com.tomato.live.dispatch;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Spatial index abstraction for rider real-time coordinates and proximity queries.
 */
public interface RiderGeoStore {

    record GeoPoint(double latitude, double longitude, Instant updatedAt) {}

    record RiderDistance(String riderId, double distanceKm) {}

    void updateRiderLocation(String riderId, double latitude, double longitude);

    void markRiderOffline(String riderId);

    List<RiderDistance> findNearestRiders(double latitude, double longitude, double radiusKm, int limit);

    Optional<GeoPoint> getRiderLocation(String riderId);
}
