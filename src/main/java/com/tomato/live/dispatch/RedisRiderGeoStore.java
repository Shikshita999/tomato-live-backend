package com.tomato.live.dispatch;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.geo.Circle;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Production Redis GEO implementation using GEOADD, GEORADIUS, and TTL heartbeat keys.
 */
@Component
@ConditionalOnProperty(name = "app.geo.mode", havingValue = "redis", matchIfMissing = true)
public class RedisRiderGeoStore implements RiderGeoStore {

    static final String RIDERS_GEO_KEY = "tomato:riders:geo";
    static final String HEARTBEAT_PREFIX = "tomato:riders:heartbeat:";

    private final StringRedisTemplate redisTemplate;
    private final long offlineTimeoutSeconds;

    public RedisRiderGeoStore(StringRedisTemplate redisTemplate,
                              @Value("${app.geo.rider-offline-timeout-seconds:60}") long offlineTimeoutSeconds) {
        this.redisTemplate = redisTemplate;
        this.offlineTimeoutSeconds = offlineTimeoutSeconds;
    }

    @Override
    public void updateRiderLocation(String riderId, double latitude, double longitude) {
        redisTemplate.opsForGeo().add(RIDERS_GEO_KEY, new Point(longitude, latitude), riderId);
        redisTemplate.opsForValue().set(
                HEARTBEAT_PREFIX + riderId,
                String.valueOf(Instant.now().toEpochMilli()),
                Duration.ofSeconds(offlineTimeoutSeconds)
        );
    }

    @Override
    public void markRiderOffline(String riderId) {
        redisTemplate.opsForGeo().remove(RIDERS_GEO_KEY, riderId);
        redisTemplate.delete(HEARTBEAT_PREFIX + riderId);
    }

    @Override
    public List<RiderDistance> findNearestRiders(double latitude, double longitude, double radiusKm, int limit) {
        Circle circle = new Circle(new Point(longitude, latitude), new Distance(radiusKm, Metrics.KILOMETERS));
        RedisGeoCommands.GeoRadiusCommandArgs args = RedisGeoCommands.GeoRadiusCommandArgs
                .newGeoRadiusArgs()
                .includeDistance()
                .sortAscending()
                .limit(Math.max(limit * 3, 50));

        GeoResults<RedisGeoCommands.GeoLocation<String>> results = redisTemplate.opsForGeo().radius(RIDERS_GEO_KEY, circle, args);
        if (results == null) {
            return List.of();
        }

        List<RiderDistance> activeRiders = new ArrayList<>();
        for (GeoResult<RedisGeoCommands.GeoLocation<String>> result : results) {
            String riderId = result.getContent().getName();
            Boolean alive = redisTemplate.hasKey(HEARTBEAT_PREFIX + riderId);
            if (Boolean.TRUE.equals(alive)) {
                double distanceKm = result.getDistance() != null ? result.getDistance().getValue() : 0.0;
                activeRiders.add(new RiderDistance(riderId, distanceKm));
                if (activeRiders.size() >= limit) {
                    break;
                }
            }
        }
        return activeRiders;
    }

    @Override
    public Optional<GeoPoint> getRiderLocation(String riderId) {
        List<Point> positions = redisTemplate.opsForGeo().position(RIDERS_GEO_KEY, riderId);
        if (positions == null || positions.isEmpty() || positions.get(0) == null) {
            return Optional.empty();
        }
        Point point = positions.get(0);
        String ts = redisTemplate.opsForValue().get(HEARTBEAT_PREFIX + riderId);
        Instant updatedAt = ts != null ? Instant.ofEpochMilli(Long.parseLong(ts)) : null;
        return Optional.of(new GeoPoint(point.getY(), point.getX(), updatedAt));
    }
}
