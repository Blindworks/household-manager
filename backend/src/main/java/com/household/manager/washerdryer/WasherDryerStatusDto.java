package com.household.manager.washerdryer;

import java.time.LocalDateTime;

/** Current detection for the admin page. */
public record WasherDryerStatusDto(
        String mode,
        LocalDateTime runningSince,
        String lastFinished,
        LocalDateTime lastFinishedAt
) {

    static WasherDryerStatusDto from(WasherDryerState state) {
        return new WasherDryerStatusDto(state.mode().stateValue(), state.runningSince(),
                state.lastFinished() == null ? null : state.lastFinished().stateValue(), state.lastFinishedAt());
    }
}
