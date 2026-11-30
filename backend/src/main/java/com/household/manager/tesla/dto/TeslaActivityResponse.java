package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.household.manager.tesla.activity.TeslaActivityKind;

import java.time.LocalDateTime;
import java.util.List;

/**
 * GET /v1/tesla/activity — what the car did in the last {@code hours} hours, built only from the
 * recorded drives, charges and parking periods. Times are local household time and poll times.
 *
 * @param totals         time per kind, always all four kinds; the minutes add up to the window
 * @param distanceKm     sum of the recorded drives touching the window (whole drives)
 * @param energyAddedKwh sum of the recorded charges touching the window (whole sessions)
 * @param segments       the timeline, oldest first, without gaps or overlaps
 * @param battery        battery level at the start and end of every recorded item inside the window
 */
public record TeslaActivityResponse(int hours, LocalDateTime from, LocalDateTime to, List<Total> totals,
                                    double distanceKm, double energyAddedKwh, List<Segment> segments,
                                    List<BatteryPoint> battery) {

    public record Total(TeslaActivityKind kind, long minutes, int percent) {
    }

    /** Battery, distance and energy describe the whole recorded item, also when it is clipped. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Segment(
            TeslaActivityKind kind,
            Long sourceId,
            LocalDateTime startedAt,
            LocalDateTime endedAt,
            long minutes,
            boolean ongoing,
            Integer startBattery,
            Integer endBattery,
            Double distanceKm,
            Double energyAddedKwh,
            Boolean atHome
    ) {
    }

    public record BatteryPoint(LocalDateTime at, int battery) {
    }
}
