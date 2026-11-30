package com.household.manager.tesla.idle;

import com.household.manager.tesla.TeslaVehicleSnapshot;

import java.time.Instant;

/**
 * One polled state of the car as the idle tracking needs it. Values the car did not send are
 * {@code null}.
 *
 * @param atHome {@code null} when the position or the home is unknown
 */
record TeslaIdlePoint(Instant at, boolean parked, Double latitude, Double longitude, Double odometerKm,
                      Integer batteryLevel, Double rangeKm, Boolean pluggedIn, Boolean sentryMode,
                      Boolean climateOn, Double outsideTemp, Boolean atHome) {

    /** Parked = neither in gear D/R/N nor charging. */
    static TeslaIdlePoint of(TeslaVehicleSnapshot snapshot, Instant fallbackTime, Boolean atHome) {
        Instant time = snapshot.measuredAt() != null ? snapshot.measuredAt() : fallbackTime;
        return new TeslaIdlePoint(time, !snapshot.isDriving() && !snapshot.isCharging(), snapshot.latitude(),
                snapshot.longitude(), snapshot.odometerKm(), snapshot.batteryLevel(), snapshot.rangeKm(),
                snapshot.pluggedIn(), snapshot.sentryMode(), snapshot.climateOn(), snapshot.outsideTemp(), atHome);
    }
}
