package com.tomato.live.unit;

import com.tomato.live.dispatch.RedisRiderGeoStore;
import com.tomato.live.dispatch.RiderGeoStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.geo.*;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.GeoOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RedisRiderGeoStoreUnitTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private GeoOperations<String, String> geoOperations;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private RedisRiderGeoStore geoStore;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForGeo()).thenReturn(geoOperations);
        geoStore = new RedisRiderGeoStore(redisTemplate, 60);
    }

    @Test
    void updateRiderLocationWritesGeoAnd60sHeartbeatTtl() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        geoStore.updateRiderLocation("rider-1", 12.9716, 77.5946);

        verify(geoOperations).add(eq("tomato:riders:geo"), eq(new Point(77.5946, 12.9716)), eq("rider-1"));
        verify(valueOperations).set(eq("tomato:riders:heartbeat:rider-1"), anyString(), eq(Duration.ofSeconds(60)));
    }

    @Test
    void findNearestRidersFiltersExpiredHeartbeats() {
        GeoResult<RedisGeoCommands.GeoLocation<String>> r1 = new GeoResult<>(
                new RedisGeoCommands.GeoLocation<>("rider-active", new Point(77.59, 12.97)),
                new Distance(0.4, Metrics.KILOMETERS)
        );
        GeoResult<RedisGeoCommands.GeoLocation<String>> r2 = new GeoResult<>(
                new RedisGeoCommands.GeoLocation<>("rider-stale", new Point(77.60, 12.98)),
                new Distance(0.9, Metrics.KILOMETERS)
        );
        GeoResults<RedisGeoCommands.GeoLocation<String>> geoResults = new GeoResults<>(List.of(r1, r2));

        when(geoOperations.radius(eq("tomato:riders:geo"), any(Circle.class), any(RedisGeoCommands.GeoRadiusCommandArgs.class)))
                .thenReturn(geoResults);
        when(redisTemplate.hasKey("tomato:riders:heartbeat:rider-active")).thenReturn(true);
        when(redisTemplate.hasKey("tomato:riders:heartbeat:rider-stale")).thenReturn(false);

        List<RiderGeoStore.RiderDistance> nearest = geoStore.findNearestRiders(12.9716, 77.5946, 5.0, 10);

        assertThat(nearest).hasSize(1);
        assertThat(nearest.get(0).riderId()).isEqualTo("rider-active");
        assertThat(nearest.get(0).distanceKm()).isEqualTo(0.4);
    }

    @Test
    void markRiderOfflineRemovesGeoAndHeartbeat() {
        geoStore.markRiderOffline("rider-1");

        verify(geoOperations).remove("tomato:riders:geo", "rider-1");
        verify(redisTemplate).delete("tomato:riders:heartbeat:rider-1");
    }
}
