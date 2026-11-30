package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;
import java.util.List;

/**
 * GET /v1/tesla/drives — drives of the period, newest first. Times are local household time and
 * poll times: the real drive lies between {@code startedAt} and {@code endedAt}.
 */
public record TeslaDrivesResponse(int days, int count, double totalDistanceKm, List<Drive> drives) {

    /**
     * @param observed    at least one poll saw the car driving; {@code false} = the drive lay between two polls
     * @param batteryUsed percentage points used (negative when the battery rose, e.g. regeneration downhill)
     * @param route       {@code [lat, lon]} pairs, start and end included
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Drive(
            long id,
            LocalDateTime startedAt,
            LocalDateTime endedAt,
            Double startLatitude,
            Double startLongitude,
            Double endLatitude,
            Double endLongitude,
            Boolean startAtHome,
            Boolean endAtHome,
            double distanceKm,
            double odometerKm,
            Integer startBattery,
            Integer endBattery,
            Integer batteryUsed,
            Double rangeUsedKm,
            Double outsideTemp,
            Double maxSpeedKmh,
            boolean observed,
            List<double[]> route,
            String startPlace,
            String endPlace
    ) {

        /** Copy with the saved places at start and end ({@code null} outside all places). */
        public Drive named(com.household.manager.tesla.place.TeslaPlaceMatcher places) {
            return new Drive(id, startedAt, endedAt, startLatitude, startLongitude, endLatitude, endLongitude,
                    startAtHome, endAtHome, distanceKm, odometerKm, startBattery, endBattery, batteryUsed,
                    rangeUsedKm, outsideTemp, maxSpeedKmh, observed, route, places.nameAt(startLatitude,
                    startLongitude), places.nameAt(endLatitude, endLongitude));
        }
    }
}
