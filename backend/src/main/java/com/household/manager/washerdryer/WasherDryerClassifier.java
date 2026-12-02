package com.household.manager.washerdryer;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Single rule set that tells washer and dryer apart from the power curve of their shared plug.
 *
 * <p>Measured 2026-12-02: the washer heats with about 2000 W for a few minutes, then turns
 * the drum at 30-250 W for two hours; the dryer heater draws about 2800-3000 W from the
 * first minute. So any reading at or above {@code dryerWatts} means dryer, and a run that has
 * not reached it within {@code classifyMinutes} is the washer. A washer run later reaching
 * {@code dryerWatts} is upgraded to dryer (never the other way round).
 *
 * <p>A run ends after {@code offMinutes} below {@code offWatts} (the washer idles at 1-3 W
 * after the program). A run that ends while still {@code STARTING} is not recorded as finished.
 */
public final class WasherDryerClassifier {

    private WasherDryerClassifier() {
    }

    /**
     * @param watts current reading, null when unknown (stale, unreachable): nothing changes
     */
    public static WasherDryerState step(WasherDryerState state, Double watts, LocalDateTime now,
                                        WasherDryerSettings settings) {
        if (watts == null || !Double.isFinite(watts)) {
            return state;
        }
        if (state.mode() == MachineMode.OFF) {
            if (watts < settings.startWatts()) {
                return state;
            }
            MachineMode mode = watts >= settings.dryerWatts() ? MachineMode.DRYER : MachineMode.STARTING;
            return new WasherDryerState(mode, now, null, state.lastFinished(), state.lastFinishedAt());
        }

        MachineMode mode = classify(state, watts, now, settings);
        if (watts >= settings.offWatts()) {
            return new WasherDryerState(mode, state.runningSince(), null, state.lastFinished(), state.lastFinishedAt());
        }
        LocalDateTime quietSince = state.quietSince() != null ? state.quietSince() : now;
        if (Duration.between(quietSince, now).toMinutes() < settings.offMinutes()) {
            return new WasherDryerState(mode, state.runningSince(), quietSince, state.lastFinished(), state.lastFinishedAt());
        }
        if (mode == MachineMode.STARTING) {
            return new WasherDryerState(MachineMode.OFF, null, null, state.lastFinished(), state.lastFinishedAt());
        }
        return new WasherDryerState(MachineMode.OFF, null, null, mode, quietSince);
    }

    private static MachineMode classify(WasherDryerState state, double watts, LocalDateTime now,
                                        WasherDryerSettings settings) {
        if (watts >= settings.dryerWatts()) {
            return MachineMode.DRYER;
        }
        // Only promoted while drawing power: a short blip followed by silence is no wash
        if (state.mode() == MachineMode.STARTING && watts >= settings.offWatts()
                && Duration.between(state.runningSince(), now).toMinutes() >= settings.classifyMinutes()) {
            return MachineMode.WASHER;
        }
        return state.mode();
    }
}
