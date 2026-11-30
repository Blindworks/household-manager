package com.household.manager.tesla.charge;

import com.household.manager.tesla.TeslaChargeDetails;
import com.household.manager.tesla.TeslaVehicleSnapshot;

import java.time.Instant;

/**
 * One polled state of the car as the charge tracking needs it. Values the car did not send are
 * {@code null}.
 *
 * @param atHome {@code null} when the position or the home is unknown
 */
record TeslaChargePoint(Instant at, boolean charging, Boolean pluggedIn, Double latitude, Double longitude,
                        Double odometerKm, Integer batteryLevel, Double rangeKm, Integer chargeLimit,
                        Double powerKw, Double energyAddedKwh, Double rangeAddedKm, Boolean fastCharger,
                        Double outsideTemp, Boolean atHome) {

    static TeslaChargePoint of(TeslaVehicleSnapshot snapshot, Instant fallbackTime, Boolean atHome) {
        Instant time = snapshot.measuredAt() != null ? snapshot.measuredAt() : fallbackTime;
        TeslaChargeDetails charge = snapshot.charge();
        return new TeslaChargePoint(time, snapshot.isCharging(), snapshot.pluggedIn(), snapshot.latitude(),
                snapshot.longitude(), snapshot.odometerKm(), snapshot.batteryLevel(), snapshot.rangeKm(),
                snapshot.chargeLimit(), snapshot.chargerPowerKw(),
                charge == null ? null : charge.energyAddedKwh(),
                charge == null ? null : charge.rangeAddedKm(),
                charge == null ? null : charge.fastChargerPresent(),
                snapshot.outsideTemp(), atHome);
    }

    TeslaChargePoint at(Instant time) {
        return new TeslaChargePoint(time, charging, pluggedIn, latitude, longitude, odometerKm, batteryLevel,
                rangeKm, chargeLimit, powerKw, energyAddedKwh, rangeAddedKm, fastCharger, outsideTemp, atHome);
    }
}
