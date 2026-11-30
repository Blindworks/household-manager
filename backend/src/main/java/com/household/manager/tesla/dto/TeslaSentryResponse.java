package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;
import java.util.List;

/**
 * GET /v1/tesla/sentry — sentry mode periods of the period, newest first, plus the period still
 * running. Times are local household time and poll times. Totals count only finished periods.
 *
 * @param homeMinutes minutes of finished periods at home
 * @param awayMinutes minutes of finished periods away from home
 * @param current     the sentry period still running, {@code null} while sentry mode is off or unknown
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaSentryResponse(int days, int count, long totalMinutes, long homeMinutes, long awayMinutes,
                                  int totalBatteryUsed, Session current, List<Session> sessions) {

    /**
     * @param id          {@code null} for the running period
     * @param endedAt     first observation without sentry mode (for the running one: the last poll)
     * @param lastOnAt    last poll with sentry mode on; the battery use covers {@code startedAt … lastOnAt}
     * @param batteryUsed percentage points used while sentry mode was on (negative values become 0)
     * @param usePerHour  percentage points per hour over the measured window; missing under one hour
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Session(
            Long id,
            boolean ongoing,
            LocalDateTime startedAt,
            LocalDateTime endedAt,
            LocalDateTime lastOnAt,
            long durationMinutes,
            Double latitude,
            Double longitude,
            Boolean atHome,
            Integer startBattery,
            Integer endBattery,
            Integer batteryUsed,
            Double rangeUsedKm,
            Double usePerHour,
            Double outsideTemp,
            int polls,
            String place
    ) {

        /** Copy with the saved place of the period ({@code null} outside all places). */
        public Session named(com.household.manager.tesla.place.TeslaPlaceMatcher places) {
            return new Session(id, ongoing, startedAt, endedAt, lastOnAt, durationMinutes, latitude,
                    longitude, atHome, startBattery, endBattery, batteryUsed, rangeUsedKm, usePerHour,
                    outsideTemp, polls, places.nameAt(latitude, longitude));
        }
    }
}
