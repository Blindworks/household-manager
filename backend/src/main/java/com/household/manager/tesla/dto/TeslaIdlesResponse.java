package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;
import java.util.List;

/**
 * GET /v1/tesla/idles — parking periods of the period, newest first, plus the period still
 * running. Times are local household time and poll times. Totals count only finished periods.
 *
 * @param current the parking period still running, {@code null} while driving/charging or unknown
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaIdlesResponse(int days, int count, long totalMinutes, int totalBatteryLost,
                                 double totalRangeLostKm, Idle current, List<Idle> idles) {

    /**
     * @param id              {@code null} for the running period
     * @param measuredUntil   last awake parked poll; the loss covers {@code startedAt … measuredUntil}
     * @param batteryLost     percentage points lost (negative values become 0)
     * @param lossPerDay      percentage points per 24 h over the measured window; missing under one hour
     * @param asleepPercent   estimated share of the period the car slept
     * @param pluggedIn       plugged in at some poll (loss is then not pure phantom drain)
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Idle(
            Long id,
            boolean ongoing,
            LocalDateTime startedAt,
            LocalDateTime endedAt,
            LocalDateTime measuredUntil,
            long durationMinutes,
            Double latitude,
            Double longitude,
            Boolean atHome,
            Integer startBattery,
            Integer endBattery,
            Integer batteryLost,
            Double startRangeKm,
            Double endRangeKm,
            Double rangeLostKm,
            Double lossPerDay,
            int asleepPercent,
            boolean pluggedIn,
            boolean sentryUsed,
            boolean climateUsed,
            Double outsideTemp,
            int polls,
            String place
    ) {

        /** Copy with the saved place of the period ({@code null} outside all places). */
        public Idle named(com.household.manager.tesla.place.TeslaPlaceMatcher places) {
            return new Idle(id, ongoing, startedAt, endedAt, measuredUntil, durationMinutes, latitude,
                    longitude, atHome, startBattery, endBattery, batteryLost, startRangeKm, endRangeKm,
                    rangeLostKm, lossPerDay, asleepPercent, pluggedIn, sentryUsed, climateUsed, outsideTemp,
                    polls, places.nameAt(latitude, longitude));
        }
    }
}
