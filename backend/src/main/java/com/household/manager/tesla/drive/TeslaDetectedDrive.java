package com.household.manager.tesla.drive;

import java.util.List;

/**
 * A finished drive as the detector derived it from polled states.
 *
 * @param start    last state before the drive (parked or asleep); its time is the earliest possible start
 * @param end      first parked state after the drive; its time is the latest possible end
 * @param route    positions in order, start and end included (only states with a position)
 * @param observed at least one poll saw the car driving; otherwise the drive happened between two polls
 * @param maxSpeedKmh highest speed seen in a driving poll, {@code null} when none was seen
 */
record TeslaDetectedDrive(String vin, TeslaDrivePoint start, TeslaDrivePoint end, List<double[]> route,
                          boolean observed, Double maxSpeedKmh) {

    double distanceKm() {
        return Math.round((end.odometerKm() - start.odometerKm()) * 10) / 10.0;
    }
}
