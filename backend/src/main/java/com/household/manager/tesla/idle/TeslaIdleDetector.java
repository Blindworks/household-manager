package com.household.manager.tesla.idle;

import com.household.manager.tesla.TeslaVehicleSnapshot;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Reconstructs parking periods ("idles", phantom drain) from polled states. Only place with this
 * rule; state lives in memory (a restart forgets the running period, the next parked poll starts a
 * new one).
 *
 * <ul>
 *   <li>A period is a run of polls that see the car parked (not in gear D/R/N and not charging),
 *       plus the polls that find it asleep. It starts at the first parked poll and ends at the last
 *       parked or asleep observation before a poll that sees the car driving or charging.</li>
 *   <li>A drive or a charge that lies completely between two parked polls splits the period: the
 *       odometer moved by at least {@link #SPLIT_DISTANCE_KM} or the battery rose by at least
 *       {@link #SPLIT_BATTERY_RISE} percentage points.</li>
 *   <li>The loss is measured from the first to the last <em>awake</em> parked poll (a sleeping car
 *       sends no values). Sleep time: an interval between two observations counts as asleep when it
 *       starts and ends with an asleep answer, half when only one
 *       end was asleep (the car fell asleep or woke up somewhere in between).</li>
 *   <li>Periods shorter than {@link #MIN_DURATION} are dropped (stop at a traffic light, poll noise).</li>
 * </ul>
 */
final class TeslaIdleDetector {

    static final double SPLIT_DISTANCE_KM = 0.3;
    /** A smaller rise is estimation noise of the battery level, not a charge. */
    static final int SPLIT_BATTERY_RISE = 2;
    static final Duration MIN_DURATION = Duration.ofMinutes(30);

    private String vin;
    private OpenIdle open;

    /** Feeds a polled state; returns a finished period when this state ended one. */
    Optional<TeslaDetectedIdle> update(TeslaVehicleSnapshot snapshot, Instant fallbackTime, Boolean atHome) {
        if (snapshot == null || snapshot.vin() == null) {
            return Optional.empty();
        }
        if (vin != null && !vin.equalsIgnoreCase(snapshot.vin())) {
            open = null;
        }
        vin = snapshot.vin();
        TeslaIdlePoint point = TeslaIdlePoint.of(snapshot, fallbackTime, atHome);
        if (point.at() == null || (open != null && !point.at().isAfter(open.lastObservedAt))) {
            return Optional.empty();
        }
        if (!point.parked()) {
            Optional<TeslaDetectedIdle> finished = finish();
            open = null;
            return finished;
        }
        if (open != null && open.splitBy(point)) {
            Optional<TeslaDetectedIdle> finished = finish();
            open = new OpenIdle(point);
            return finished;
        }
        if (open == null) {
            open = new OpenIdle(point);
        } else {
            open.add(point);
        }
        return Optional.empty();
    }

    /** The car was found asleep at {@code at}: it is still parked, the period goes on. */
    void asleep(String asleepVin, Instant at) {
        if (open == null || at == null || vin == null || !vin.equalsIgnoreCase(asleepVin)) {
            return;
        }
        open.sleep(at);
    }

    /** The period still running, or empty. */
    Optional<TeslaDetectedIdle> current() {
        return open == null ? Optional.empty() : Optional.of(open.result(vin, true));
    }

    private Optional<TeslaDetectedIdle> finish() {
        if (open == null || Duration.between(open.start.at(), open.lastObservedAt).compareTo(MIN_DURATION) < 0) {
            return Optional.empty();
        }
        return Optional.of(open.result(vin, false));
    }

    private static final class OpenIdle {
        private final TeslaIdlePoint start;
        private TeslaIdlePoint lastAwake;
        private Instant lastObservedAt;
        private boolean lastWasAsleep;
        private long asleepSeconds;
        private boolean pluggedIn;
        private boolean sentryUsed;
        private boolean climateUsed;
        private int polls;

        OpenIdle(TeslaIdlePoint first) {
            this.start = first;
            add(first);
        }

        void add(TeslaIdlePoint point) {
            if (lastWasAsleep) {
                asleepSeconds += Duration.between(lastObservedAt, point.at()).getSeconds() / 2;
            }
            lastAwake = point;
            lastObservedAt = point.at();
            lastWasAsleep = false;
            polls++;
            pluggedIn |= Boolean.TRUE.equals(point.pluggedIn());
            sentryUsed |= Boolean.TRUE.equals(point.sentryMode());
            climateUsed |= Boolean.TRUE.equals(point.climateOn());
        }

        void sleep(Instant at) {
            if (!at.isAfter(lastObservedAt)) {
                return;
            }
            long seconds = Duration.between(lastObservedAt, at).getSeconds();
            asleepSeconds += lastWasAsleep ? seconds : seconds / 2;
            lastObservedAt = at;
            lastWasAsleep = true;
        }

        boolean splitBy(TeslaIdlePoint point) {
            boolean moved = point.odometerKm() != null && lastAwake.odometerKm() != null
                    && point.odometerKm() - lastAwake.odometerKm() >= SPLIT_DISTANCE_KM;
            boolean charged = point.batteryLevel() != null && lastAwake.batteryLevel() != null
                    && point.batteryLevel() - lastAwake.batteryLevel() >= SPLIT_BATTERY_RISE;
            return moved || charged;
        }

        TeslaDetectedIdle result(String vin, boolean ongoing) {
            return new TeslaDetectedIdle(vin, start.at(), lastObservedAt, start, lastAwake, asleepSeconds, pluggedIn,
                    sentryUsed, climateUsed, polls, ongoing);
        }
    }
}
