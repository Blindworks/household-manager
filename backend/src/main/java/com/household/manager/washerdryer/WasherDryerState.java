package com.household.manager.washerdryer;

import java.time.LocalDateTime;

/**
 * Immutable detection state.
 *
 * @param mode           current mode
 * @param runningSince   start of the current run, null while off
 * @param quietSince     first quiet reading of the current run, null while it draws power
 * @param lastFinished   machine of the last completed run (WASHER or DRYER), null if unknown
 * @param lastFinishedAt when that run went quiet
 */
public record WasherDryerState(
        MachineMode mode,
        LocalDateTime runningSince,
        LocalDateTime quietSince,
        MachineMode lastFinished,
        LocalDateTime lastFinishedAt
) {

    public static WasherDryerState off() {
        return new WasherDryerState(MachineMode.OFF, null, null, null, null);
    }
}
