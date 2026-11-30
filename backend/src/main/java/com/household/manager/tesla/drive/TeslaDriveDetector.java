package com.household.manager.tesla.drive;

import com.household.manager.tesla.TeslaVehicleSnapshot;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Reconstructs drives from polled states. Only place with this rule; state lives in memory (a
 * restart forgets a drive in progress and the last parked state).
 *
 * <ul>
 *   <li>The odometer decides: a drive is the odometer moving by at least {@link #MIN_DISTANCE_KM}
 *       between a parked state and the next parked state. A drive that lies completely between two
 *       polls is therefore still found (flagged as not observed).</li>
 *   <li>Driving polls (gear D/R/N) add route points and the top speed.</li>
 *   <li>Start = the last parked state before the drive, end = the first parked state after it. Both
 *       are poll times, so the real drive lies inside that window. A poll that finds the car asleep
 *       moves the start forward ({@link #asleep}): a sleeping car is not driving.</li>
 *   <li>Several drives between two polls become one. States without an odometer are ignored.</li>
 * </ul>
 */
final class TeslaDriveDetector {

    /** Shorter odometer moves are manoeuvring or rounding, not a drive. */
    static final double MIN_DISTANCE_KM = 0.3;

    private String vin;
    /** Last parked (or asleep) state; the start of the next drive. */
    private TeslaDrivePoint anchor;
    private OpenDrive open;

    /** Feeds a polled state; returns a drive when this state ended one. */
    Optional<TeslaDetectedDrive> update(TeslaVehicleSnapshot snapshot, Instant fallbackTime, Boolean atHome) {
        if (snapshot == null || snapshot.vin() == null) {
            return Optional.empty();
        }
        if (vin != null && !vin.equalsIgnoreCase(snapshot.vin())) {
            reset();
        }
        vin = snapshot.vin();
        TeslaDrivePoint point = TeslaDrivePoint.of(snapshot, fallbackTime, atHome);
        if (point == null) {
            return Optional.empty();
        }
        if (anchor != null && point.odometerKm() < anchor.odometerKm()) {
            // odometer went back (other source, bad value): start over instead of a negative drive
            reset();
            vin = snapshot.vin();
        }
        if (snapshot.isDriving()) {
            if (open == null) {
                open = new OpenDrive(anchor != null ? anchor : point);
            }
            open.add(point);
            return Optional.empty();
        }
        Optional<TeslaDetectedDrive> finished = Optional.empty();
        if (open != null) {
            finished = open.finish(vin, point);
            open = null;
        } else if (anchor != null) {
            finished = new OpenDrive(anchor).finish(vin, point);
        }
        anchor = point;
        return finished;
    }

    /** The car was found asleep at {@code at}: it is parked, the next drive starts later. */
    void asleep(String asleepVin, Instant at) {
        if (anchor == null || open != null || at == null || vin == null || !vin.equalsIgnoreCase(asleepVin)) {
            return;
        }
        if (at.isAfter(anchor.at())) {
            anchor = anchor.at(at);
        }
    }

    private void reset() {
        vin = null;
        anchor = null;
        open = null;
    }

    private static final class OpenDrive {
        private final TeslaDrivePoint start;
        private final List<double[]> route = new ArrayList<>();
        private boolean observed;
        private Double maxSpeed;

        OpenDrive(TeslaDrivePoint start) {
            this.start = start;
            addPosition(start);
        }

        void add(TeslaDrivePoint point) {
            observed = true;
            addPosition(point);
            if (point.speedKmh() != null && (maxSpeed == null || point.speedKmh() > maxSpeed)) {
                maxSpeed = point.speedKmh();
            }
        }

        Optional<TeslaDetectedDrive> finish(String vin, TeslaDrivePoint end) {
            if (end.odometerKm() - start.odometerKm() < MIN_DISTANCE_KM) {
                return Optional.empty();
            }
            addPosition(end);
            return Optional.of(new TeslaDetectedDrive(vin, start, end, List.copyOf(route), observed, maxSpeed));
        }

        private void addPosition(TeslaDrivePoint point) {
            if (!point.hasPosition()) {
                return;
            }
            double[] last = route.isEmpty() ? null : route.get(route.size() - 1);
            if (last == null || last[0] != point.latitude() || last[1] != point.longitude()) {
                route.add(new double[]{point.latitude(), point.longitude()});
            }
        }
    }
}
