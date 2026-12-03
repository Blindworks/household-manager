package com.household.manager.tesla.navigation;

import com.household.manager.tesla.TeslaException;
import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Address suggestions while typing a destination on the Tesla page. Ranked near the car's last
 * known position (no Tesla request). Short queries return nothing; the last answers are kept in a
 * small in-memory cache so retyping costs no further lookup.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TeslaAddressSearchService {

    static final int MIN_QUERY_LENGTH = 3;
    static final int MAX_QUERY_LENGTH = 200;
    private static final int CACHE_SIZE = 100;

    private final PhotonGeocodingClient client;
    private final TeslaVehicleService vehicleService;

    private final Map<String, List<AddressSuggestion>> cache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<AddressSuggestion>> eldest) {
            return size() > CACHE_SIZE;
        }
    };

    /**
     * @throws IllegalArgumentException when the query is too long (400)
     * @throws TeslaException when the search service is unreachable (502)
     */
    public List<AddressSuggestion> search(String query) {
        String trimmed = query == null ? "" : query.trim().replaceAll("\\s+", " ");
        if (trimmed.length() < MIN_QUERY_LENGTH) {
            return List.of();
        }
        if (trimmed.length() > MAX_QUERY_LENGTH) {
            throw new IllegalArgumentException("Die Suche ist zu lang.");
        }
        String key = trimmed.toLowerCase(Locale.ROOT);
        synchronized (cache) {
            List<AddressSuggestion> cached = cache.get(key);
            if (cached != null) {
                return cached;
            }
        }
        List<AddressSuggestion> result = lookup(trimmed);
        synchronized (cache) {
            cache.put(key, result);
        }
        return result;
    }

    private List<AddressSuggestion> lookup(String query) {
        TeslaVehicleSnapshot car = vehicleService.currentVehicle();
        Double lat = car == null ? null : car.latitude();
        Double lon = car == null ? null : car.longitude();
        try {
            return client.search(query, lat, lon);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TeslaException("Adresssuche abgebrochen.", e);
        } catch (IOException e) {
            log.warn("Address search failed: {}", e.getMessage());
            throw new TeslaException("Adresssuche nicht erreichbar.", e);
        }
    }
}
