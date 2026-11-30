package com.household.manager.tesla.nearby;

import com.fasterxml.jackson.databind.JsonNode;
import com.household.manager.tesla.TeslaVehicleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Superchargers and destination chargers near the car, always from the Tesla Fleet API (never
 * Tessie, whatever source is chosen). Asked only when a
 * user taps the button on {@code /tesla}: one billed request (and a wake when the car sleeps).
 * No polling, no entities, no history. A second tap within {@link #REUSE_WINDOW} gets the
 * previous answer instead of a new billed request.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TeslaNearbyChargingService {

    /** A repeated tap within this window reuses the last answer. */
    static final Duration REUSE_WINDOW = Duration.ofMinutes(1);

    private static final int MAX_LOGGED_CHARS = 4000;

    private final TeslaVehicleService vehicleService;
    private final Clock clock;

    private String lastVin;
    private Instant lastFetchedAt;
    private List<TeslaChargingSite> lastSites;

    /**
     * @throws IllegalStateException when Tesla is not set up (400)
     * @throws com.household.manager.tesla.TeslaException when Tesla cannot be reached (502)
     */
    public synchronized TeslaNearbyChargingResponse find() {
        return vehicleService.readFromFleet((fleet, vin) -> {
            Instant now = clock.instant();
            if (lastSites != null && vin.equalsIgnoreCase(lastVin)
                    && Duration.between(lastFetchedAt, now).compareTo(REUSE_WINDOW) < 0) {
                return response(lastFetchedAt, true, lastSites);
            }
            JsonNode body = fleet.nearbyChargingSites(vin);
            List<TeslaChargingSite> sites = TeslaNearbyChargingParser.parse(body);
            log.info("Tesla nearby charging for {}: {} sites, raw answer: {}", vin, sites.size(), abbreviate(body));
            lastVin = vin;
            lastFetchedAt = now;
            lastSites = sites;
            return response(now, false, sites);
        });
    }

    /** Raw answer for the log (field names were never checked against a real response). */
    private static String abbreviate(JsonNode body) {
        String text = String.valueOf(body);
        return text.length() <= MAX_LOGGED_CHARS ? text : text.substring(0, MAX_LOGGED_CHARS) + " …";
    }

    private TeslaNearbyChargingResponse response(Instant fetchedAt, boolean cached, List<TeslaChargingSite> sites) {
        return new TeslaNearbyChargingResponse(LocalDateTime.ofInstant(fetchedAt, clock.getZone()), cached, sites);
    }
}
