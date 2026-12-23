package com.tomato.live.scheduler;

import com.tomato.live.dispatch.RiderGeoStore;
import com.tomato.live.entity.Rider;
import com.tomato.live.entity.RiderStatus;
import com.tomato.live.repository.RiderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Marks riders OFFLINE when they have not sent a location ping within 60 seconds.
 */
@Component
public class RiderOfflineScheduler {

    private static final Logger log = LoggerFactory.getLogger(RiderOfflineScheduler.class);

    private final RiderRepository riderRepository;
    private final RiderGeoStore riderGeoStore;
    private final long offlineTimeoutSeconds;

    public RiderOfflineScheduler(RiderRepository riderRepository,
                                 RiderGeoStore riderGeoStore,
                                 @Value("${app.geo.rider-offline-timeout-seconds:60}") long offlineTimeoutSeconds) {
        this.riderRepository = riderRepository;
        this.riderGeoStore = riderGeoStore;
        this.offlineTimeoutSeconds = offlineTimeoutSeconds;
    }

    @Scheduled(fixedDelayString = "${app.scheduler.rider-offline-check-ms:5000}")
    @Transactional
    public void markInactiveRidersOffline() {
        Instant cutoff = Instant.now().minusSeconds(offlineTimeoutSeconds);
        List<Rider> inactiveRiders = riderRepository.findInactiveRiders(RiderStatus.ONLINE, cutoff);
        for (Rider rider : inactiveRiders) {
            rider.setStatus(RiderStatus.OFFLINE);
            riderRepository.save(rider);
            riderGeoStore.markRiderOffline(rider.getId());
            log.info("Marked rider {} OFFLINE after {}s of inactivity", rider.getId(), offlineTimeoutSeconds);
        }
    }
}
