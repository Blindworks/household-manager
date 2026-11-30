package com.household.manager.tesla.sentry;

import com.household.manager.tesla.TeslaVehicleSnapshot;

import java.time.Instant;
import java.util.Optional;

/**
 * Reconstructs sentry mode periods from polled states ({@code vehicle_state.sentry_mode}). Only
 * place with this rule; state lives in memory (a restart forgets the running period, the next poll
 * with sentry mode on starts a new one).
 *
 * <ul>
 *   <li>A period is a run of polls with sentry mode on. It starts at the first such poll and ends at
 *       the first observation without it: a poll with sentry mode off, an asleep answer (a car in
 *       sentry mode never sleeps) or a poll after the car moved.</li>
 *   <li>A poll that does not report sentry mode changes nothing.</li>
 *   <li>The odometer moving by at least {@link #SPLIT_DISTANCE_KM} between two polls with sentry
 *       mode on means a drive in between (sentry mode is off while driving): the period ends there
 *       and a new one starts at the new place.</li>
 *   <li>Sentry events (motion, alarm) are not visible: they need Fleet Telemetry.</li>
 * </ul>
 */
final class TeslaSentryDetector {

    static final double SPLIT_DISTANCE_KM = 0.3;

    private String vin;
    private OpenSentry open;

    /** Feeds a polled state; returns a finished period when this state ended one. */
    Optional<TeslaDetectedSentry> update(TeslaVehicleSnapshot snapshot, Instant fallbackTime, Boolean atHome) {
        if (snapshot == null || snapshot.vin() == null) {
            return Optional.empty();
        }
        if (vin != null && !vin.equalsIgnoreCase(snapshot.vin())) {
            open = null;
        }
        vin = snapshot.vin();
        TeslaSentryPoint point = TeslaSentryPoint.of(snapshot, fallbackTime, atHome);
        if (point.at() == null || point.sentryMode() == null
                || (open != null && !point.at().isAfter(open.lastOn.at()))) {
            return Optional.empty();
        }
        if (!point.sentryMode()) {
            return finish(point.at(), null);
        }
        if (open != null && open.movedTo(point)) {
            return finish(point.at(), point);
        }
        if (open == null) {
            open = new OpenSentry(point);
        } else {
            open.add(point);
        }
        return Optional.empty();
    }

    /** The car was found asleep at {@code at}: sentry mode is off. */
    Optional<TeslaDetectedSentry> asleep(String asleepVin, Instant at) {
        if (open == null || at == null || vin == null || !vin.equalsIgnoreCase(asleepVin)
                || !at.isAfter(open.lastOn.at())) {
            return Optional.empty();
        }
        return finish(at, null);
    }

    /** The period still running, or empty. */
    Optional<TeslaDetectedSentry> current() {
        return open == null ? Optional.empty() : Optional.of(open.result(vin, open.lastOn.at(), true));
    }

    private Optional<TeslaDetectedSentry> finish(Instant endedAt, TeslaSentryPoint next) {
        Optional<TeslaDetectedSentry> finished = open == null
                ? Optional.empty() : Optional.of(open.result(vin, endedAt, false));
        open = next == null ? null : new OpenSentry(next);
        return finished;
    }

    private static final class OpenSentry {
        private final TeslaSentryPoint start;
        private TeslaSentryPoint lastOn;
        private int polls;

        OpenSentry(TeslaSentryPoint first) {
            this.start = first;
            add(first);
        }

        void add(TeslaSentryPoint point) {
            lastOn = point;
            polls++;
        }

        boolean movedTo(TeslaSentryPoint point) {
            return point.odometerKm() != null && lastOn.odometerKm() != null
                    && point.odometerKm() - lastOn.odometerKm() >= SPLIT_DISTANCE_KM;
        }

        TeslaDetectedSentry result(String vin, Instant endedAt, boolean ongoing) {
            return new TeslaDetectedSentry(vin, start.at(), endedAt, start, lastOn, polls, ongoing);
        }
    }
}
