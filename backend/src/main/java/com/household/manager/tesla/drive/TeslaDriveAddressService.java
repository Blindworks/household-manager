package com.household.manager.tesla.drive;

import com.household.manager.tesla.navigation.PhotonGeocodingClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Street addresses at the start and end of a drive, looked up only when a drive's details are opened
 * (Photon reverse geocoding, no Tesla request). Answers are cached in memory by position rounded to about
 * 10 m; a failed lookup is not cached and gives no address. Never throws.
 */
@Service
@Slf4j
@RequiredArgsConstructor
class TeslaDriveAddressService {

    static final int CACHE_SIZE = 500;

    private final PhotonGeocodingClient client;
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
        try {
            Optional<String> address = client.reverse(latitude, longitude);
            synchronized (cache) {
                cache.put(key, address);
            }
            return address.orElse(null);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception ex) {
            log.debug("Tesla drive address not found: {}", ex.getMessage());
            return null;
        }
    }
}
