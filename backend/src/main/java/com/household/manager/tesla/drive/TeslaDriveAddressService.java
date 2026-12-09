package com.household.manager.tesla.drive;

import com.household.manager.tesla.navigation.PhotonGeocodingClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Street addresses at the start and end of a drive, looked up only when a drive's details are opened
 * (Photon reverse geocoding, no Tesla request). Answers are cached in memory by position rounded to about
 * 10 m; a failed lookup gives no address and is not retried for {@link #FAILURE_PAUSE}, so an unreachable
 * geocoder does not make every opened drive wait for its timeout. Never throws.
 */
@Service
@Slf4j
@RequiredArgsConstructor
class TeslaDriveAddressService {

    static final int CACHE_SIZE = 500;
    static final Duration FAILURE_PAUSE = Duration.ofMinutes(10);

    private final PhotonGeocodingClient client;
    private final Clock clock;
    private final Map<String, Instant> failedAt = new ConcurrentHashMap<>();
    private final Map<String, Optional<String>> cache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Optional<String>> eldest) {
            return size() > CACHE_SIZE;
        }
    };

    /** Address at the position, {@code null} without position, when unknown or when the lookup failed. */
    String addressAt(Double latitude, Double longitude) {
        if (latitude == null || longitude == null) {
            return null;
        }
        String key = String.format(Locale.ROOT, "%.4f,%.4f", latitude, longitude);
        synchronized (cache) {
            Optional<String> cached = cache.get(key);
            if (cached != null) {
                return cached.orElse(null);
            }
        }
        Instant failed = failedAt.get(key);
        if (failed != null && clock.instant().isBefore(failed.plus(FAILURE_PAUSE))) {
            return null;
        }
        try {
            Optional<String> address = client.reverse(latitude, longitude);
            synchronized (cache) {
                cache.put(key, address);
            }
            failedAt.remove(key);
            return address.orElse(null);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception ex) {
            log.debug("Tesla drive address not found: {}", ex.getMessage());
            if (failedAt.size() > CACHE_SIZE) {
                failedAt.clear();
            }
            failedAt.put(key, clock.instant());
            return null;
        }
    }
}
