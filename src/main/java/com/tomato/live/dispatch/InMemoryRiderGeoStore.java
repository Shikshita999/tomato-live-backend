package com.tomato.live.dispatch;

import com.tomato.live.util.GeoUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory GEO index used when running in local/test mode without a Redis server.
 */
@Component
@ConditionalOnProperty(name = "app.geo.mode", havingValue = "in-memory")
public class InMemoryRiderGeoStore implements RiderGeoStore {

    private final ConcurrentHashMap<String, GeoPoint> locations = new ConcurrentHashMap<>();
    private final long offlineTimeoutSeconds;

    public InMemoryRiderGeoStore(@Value("${app.geo.rider-offline-timeout-seconds:60}") long offlineTimeoutSeconds) {
        this.offlineTimeoutSeconds = offlineTimeoutSeconds;
    }

    @Override
    public void updateRiderLocation(String riderId, double latitude, double longitude) {
        locations.put(riderId, new GeoPoint(latitude, longitude, Instant.now()));
    }

    @Override
    public void markRiderOffline(String riderId) {
        locations.remove(riderId);
    }

    @Override
    public List<RiderDistance> findNearestRiders(double latitude, double longitude, double radiusKm, int limit) {
        Instant cutoff = Instant.now().minusSeconds(offlineTimeoutSeconds);
        return locations.entrySet().stream()
                .filter(entry -> entry.getValue().updatedAt().isAfter(cutoff))
                .map(entry -> new RiderDistance(
                        entry.getKey(),
                        GeoUtils.haversineKm(latitude, longitude, entry.getValue().latitude(), entry.getValue().longitude())
                ))
                .filter(rd -> rd.distanceKm() <= radiusKm)
                .sorted(Comparator.comparingDouble(RiderDistance::distanceKm))
                .limit(limit)
                .toList();
    }

    @Override
    public Optional<GeoPoint> getRiderLocation(String riderId) {
        return Optional.ofNullable(locations.get(riderId));
    }
}
