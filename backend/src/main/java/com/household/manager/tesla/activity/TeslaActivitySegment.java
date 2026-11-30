package com.household.manager.tesla.activity;

import java.time.LocalDateTime;

/**
 * One recorded drive, charge or parking period as input of {@link TeslaActivityTimeline}, or one
 * piece of the finished timeline. Battery, distance and energy always describe the whole recorded
 * item, also when only a part of it lies in the window.
 *
 * @param sourceId id of the drive/charge/idle row, {@code null} for the running period and gaps
 */
public record TeslaActivitySegment(
        TeslaActivityKind kind,
        Long sourceId,
        LocalDateTime startedAt,
        LocalDateTime endedAt,
        boolean ongoing,
        Integer startBattery,
        Integer endBattery,
        Double distanceKm,
        Double energyAddedKwh,
        Boolean atHome
) {

    static TeslaActivitySegment gap(LocalDateTime from, LocalDateTime to) {
        return new TeslaActivitySegment(TeslaActivityKind.UNKNOWN, null, from, to, false, null, null, null, null,
                null);
    }

    TeslaActivitySegment between(LocalDateTime from, LocalDateTime to) {
        return new TeslaActivitySegment(kind, sourceId, from, to, ongoing, startBattery, endBattery, distanceKm,
                energyAddedKwh, atHome);
    }
}
