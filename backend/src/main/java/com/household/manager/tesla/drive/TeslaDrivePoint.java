package com.household.manager.tesla.drive;

import com.household.manager.tesla.TeslaVehicleSnapshot;

import java.time.Instant;

/**
 * One polled state of the car as the drive tracking needs it.
 *
 * @param atHome {@code null} when the position or the home is unknown
 */
record TeslaDrivePoint(Instant at, Double latitude, Double longitude, double odometerKm, Integer batteryLevel,
                       Double rangeKm, Double outsideTemp, Double speedKmh, Boolean atHome) {

    /** {@code null} without an odometer reading: without it no drive can be measured. */
    static TeslaDrivePoint of(TeslaVehicleSnapshot snapshot, Instant fallbackTime, Boolean atHome) {
        if (snapshot.odometerKm() == null) {
            return null;
        }
        Instant time = snapshot.measuredAt() != null ? snapshot.measuredAt() : fallbackTime;
        return new TeslaDrivePoint(time, snapshot.latitude(), snapshot.longitude(), snapshot.odometerKm(),
                snapshot.batteryLevel(), snapshot.rangeKm(), snapshot.outsideTemp(), snapshot.speedKmh(), atHome);
    }

    TeslaDrivePoint at(Instant time) {
        return new TeslaDrivePoint(time, latitude, longitude, odometerKm, batteryLevel, rangeKm, outsideTemp,
                speedKmh, atHome);
    }

    boolean hasPosition() {
        return latitude != null && longitude != null;
    }
}
