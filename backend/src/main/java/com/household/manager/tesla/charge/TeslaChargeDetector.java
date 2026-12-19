package com.household.manager.tesla.charge;

import com.household.manager.tesla.TeslaVehicleSnapshot;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Reconstructs charging sessions from polled states. Only place with this rule; state lives in
 * memory. After a restart {@link TeslaChargeService} replays the stored state history once, so a
 * session in progress keeps its real start (time, battery) instead of starting at the first poll
 * after the restart.
 *
 * <ul>
 *   <li>A session is a run of polls with charging state {@code Charging}/{@code Starting}
 *       ({@link TeslaVehicleSnapshot#isCharging()}). It starts at the first such poll and ends at the
 *       first poll that no longer charges, or when the car is found asleep.</li>
 *   <li>Start values come from the poll before the session when the car was already plugged in there
 *       (scheduled charging waits at that level), else from the first charging poll. End values come
 *       from the end poll while the car is still plugged in ({@code Complete}/{@code Stopped}), else
 *       from the last charging poll (the car may have been unplugged and driven in between).</li>
 *   <li>Energy and range added are the highest values of {@code charge_energy_added} /
 *       {@code charge_miles_added_rated} seen in the session (the car counts them per session).</li>
 *   <li>A session with less than {@link #MIN_ENERGY_KWH} and less than one percentage point is noise
 *       and dropped. A session that lies completely between two polls is not found.</li>
 * </ul>
 */
final class TeslaChargeDetector {

    static final double MIN_ENERGY_KWH = 0.1;

    private String vin;
    /** Last state that did not charge; may become the start values of the next session. */
    private TeslaChargePoint before;
    private OpenCharge open;

    Optional<TeslaDetectedCharge> update(TeslaVehicleSnapshot snapshot, Instant fallbackTime, Boolean atHome) {
        if (snapshot == null || snapshot.vin() == null) {
            return Optional.empty();
        }
        if (vin != null && !vin.equalsIgnoreCase(snapshot.vin())) {
            before = null;
            open = null;
        }
        vin = snapshot.vin();
        return update(TeslaChargePoint.of(snapshot, fallbackTime, atHome));
    }

    /**
     * Feeds one stored read of {@code pointVin} (replay of the state history after a restart).
     * Same rule as {@link #update(TeslaVehicleSnapshot, Instant, Boolean)}.
     */
    Optional<TeslaDetectedCharge> replay(String pointVin, TeslaChargePoint point) {
        if (pointVin == null || point == null) {
            return Optional.empty();
        }
        if (vin != null && !vin.equalsIgnoreCase(pointVin)) {
            before = null;
            open = null;
        }
        vin = pointVin;
        return update(point);
    }

    /** {@code true} until the detector has seen any state since the process started. */
    boolean isEmpty() {
        return vin == null;
    }

    private Optional<TeslaDetectedCharge> update(TeslaChargePoint point) {
        if (point.at() == null) {
            return Optional.empty();
        }
        if (point.charging()) {
            if (open == null) {
                open = new OpenCharge(before, point);
            }
            open.add(point);
            return Optional.empty();
        }
        Optional<TeslaDetectedCharge> finished = Optional.empty();
        if (open != null) {
            finished = open.finish(vin, point.at(), Boolean.TRUE.equals(point.pluggedIn()) ? point : null);
            open = null;
        }
        before = point;
        return finished;
    }

    /** The car was found asleep at {@code at}: a running session has ended (a charging car stays awake). */
    Optional<TeslaDetectedCharge> asleep(String asleepVin, Instant at) {
        if (open == null || at == null || vin == null || !vin.equalsIgnoreCase(asleepVin)) {
            return Optional.empty();
        }
        Optional<TeslaDetectedCharge> finished = open.finish(vin, at, null);
        before = open.last.at(at);
        open = null;
        return finished;
    }

    /**
     * The session running right now as far as polled ({@code endedAt} and end values = last charging poll),
     * without the noise filter. Empty when the car is not charging or belongs to another VIN.
     */
    Optional<TeslaDetectedCharge> running(String runningVin) {
        if (open == null || vin == null || runningVin == null || !vin.equalsIgnoreCase(runningVin)) {
            return Optional.empty();
        }
        return Optional.of(open.snapshot(vin));
    }

    private static final class OpenCharge {
        private final TeslaChargePoint start;
        private final Instant startedAt;
        private final List<Number[]> curve = new ArrayList<>();
        private TeslaChargePoint last;
        private Double energy;
        private Double range;
        private Double maxPower;
        private Boolean fastCharger;
        private int polls;

        OpenCharge(TeslaChargePoint before, TeslaChargePoint first) {
            this.startedAt = first.at();
            this.start = before != null && Boolean.TRUE.equals(before.pluggedIn()) ? before : first;
        }

        void add(TeslaChargePoint point) {
            last = point;
            polls++;
            track(point);
            curve.add(new Number[]{point.at().getEpochSecond(), point.batteryLevel(), point.powerKw()});
            maxPower = max(maxPower, point.powerKw());
        }

        Optional<TeslaDetectedCharge> finish(String vin, Instant endedAt, TeslaChargePoint pluggedEnd) {
            TeslaChargePoint end = last;
            if (pluggedEnd != null) {
                track(pluggedEnd);
                end = pluggedEnd;
            }
            if (!worthKeeping(end)) {
                return Optional.empty();
            }
            return Optional.of(new TeslaDetectedCharge(vin, startedAt, endedAt, start, end, energy, range, maxPower,
                    fastCharger, polls, List.copyOf(curve)));
        }

        TeslaDetectedCharge snapshot(String vin) {
            return new TeslaDetectedCharge(vin, startedAt, last.at(), start, last, energy, range, maxPower,
                    fastCharger, polls, List.copyOf(curve));
        }

        private void track(TeslaChargePoint point) {
            energy = max(energy, point.energyAddedKwh());
            range = max(range, point.rangeAddedKm());
            if (Boolean.TRUE.equals(point.fastCharger())) {
                fastCharger = true;
            } else if (Boolean.FALSE.equals(point.fastCharger()) && fastCharger == null) {
                fastCharger = false;
            }
        }

        private boolean worthKeeping(TeslaChargePoint end) {
            if (energy != null && energy >= MIN_ENERGY_KWH) {
                return true;
            }
            return start.batteryLevel() != null && end.batteryLevel() != null
                    && end.batteryLevel() - start.batteryLevel() >= 1;
        }

        private static Double max(Double current, Double value) {
            if (value == null) {
                return current;
            }
            return current == null || value > current ? value : current;
        }
    }
}
