package com.household.manager.tesla.sentry;

import com.household.manager.tesla.TeslaVehicleSnapshot;

import java.time.Instant;

/**
 * One polled state of the car as the sentry history needs it. Values the car did not send are
 * {@code null}.
 *
 * @param sentryMode {@code null} when the poll did not report it (then the poll changes nothing)
 * @param atHome     {@code null} when the position or the home is unknown
 */
record TeslaSentryPoint(Instant at, Boolean sentryMode, Double latitude, Double longitude, Double odometerKm,
                        Integer batteryLevel, Double rangeKm, Double outsideTemp, Boolean atHome) {

    static TeslaSentryPoint of(TeslaVehicleSnapshot snapshot, Instant fallbackTime, Boolean atHome) {
        Instant time = snapshot.measuredAt() != null ? snapshot.measuredAt() : fallbackTime;
        return new TeslaSentryPoint(time, snapshot.sentryMode(), snapshot.latitude(), snapshot.longitude(),
                snapshot.odometerKm(), snapshot.batteryLevel(), snapshot.rangeKm(), snapshot.outsideTemp(), atHome);
    }
}
