package com.household.manager.tesla.nearby;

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
            List<TeslaChargingSite> sites = TeslaNearbyChargingParser.parse(fleet.nearbyChargingSites(vin));
            log.info("Tesla nearby charging for {}: {} sites", vin, sites.size());
            lastVin = vin;
            lastFetchedAt = now;
            lastSites = sites;
            return response(now, false, sites);
        });
    }

    private TeslaNearbyChargingResponse response(Instant fetchedAt, boolean cached, List<TeslaChargingSite> sites) {
        return new TeslaNearbyChargingResponse(LocalDateTime.ofInstant(fetchedAt, clock.getZone()), cached, sites);
    }
}
