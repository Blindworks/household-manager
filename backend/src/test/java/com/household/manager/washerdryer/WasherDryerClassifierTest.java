package com.household.manager.washerdryer;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WasherDryerClassifierTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 2);
    private static final WasherDryerSettings SETTINGS = WasherDryerSettings.defaults();

    /** Minute averages of "Waschmaschine Leistung" on 2026-12-02 (washer 08:33-11:08, dryer from 12:57). */
    private static final String RECORDED = "08:33 2|08:34 7|08:35 1981|08:36 1965|08:37 2004|08:39 2025|08:40 1984"
            + "|08:41 2024|08:42 2006|08:43 76|08:45 77|08:50 75|08:52 52|09:00 82|09:24 24|09:34 9|09:38 7"
            + "|09:44 11|10:00 72|10:13 140|10:14 222|10:16 15|10:23 35|10:27 17|10:29 12|10:32 11|10:43 11"
            + "|10:44 11|10:59 120|11:00 237|11:01 249|11:02 235|11:03 23|11:05 11|11:06 2|11:07 2|11:08 3"
            + "|11:09 2|11:10 0|11:12 1|11:14 1|11:16 1|11:19 1|11:22 1|11:30 1|12:00 1|12:30 1|12:56 0"
            + "|12:57 2958|12:58 2802|13:00 2780";

    @Test
    void recordedDayIsWasherThenDryer() {
        WasherDryerState state = WasherDryerState.off();
        List<String> modes = new ArrayList<>();
        for (String sample : RECORDED.split("\\|")) {
            String[] parts = sample.split(" ");
            LocalDateTime at = DAY.atTime(LocalTime.parse(parts[0]));
            state = WasherDryerClassifier.step(state, Double.valueOf(parts[1]), at, SETTINGS);
            modes.add(parts[0] + "=" + state.mode());
        }

        assertThat(modes).contains("08:34=OFF", "08:35=STARTING", "08:39=WASHER", "11:08=WASHER",
                "11:16=OFF", "12:57=DRYER", "13:00=DRYER");
        assertThat(modes).noneMatch(m -> m.startsWith("09") && !m.endsWith("WASHER"));
        assertThat(state.lastFinished()).isEqualTo(MachineMode.WASHER);
        assertThat(state.lastFinishedAt()).isEqualTo(DAY.atTime(11, 6));
    }

    @Test
    void dryerFinishesAfterQuietPeriod() {
        WasherDryerState state = run(WasherDryerState.off(), 0, 2900);
        state = run(state, 60, 2);
        state = run(state, 69, 2);
        assertThat(state.mode()).isEqualTo(MachineMode.DRYER);

        state = run(state, 70, 2);

        assertThat(state.mode()).isEqualTo(MachineMode.OFF);
        assertThat(state.lastFinished()).isEqualTo(MachineMode.DRYER);
        assertThat(state.lastFinishedAt()).isEqualTo(at(60));
    }

    @Test
    void dryerSpinningUpBeforeHeatingIsUpgraded() {
        WasherDryerState state = run(WasherDryerState.off(), 0, 300);
        assertThat(state.mode()).isEqualTo(MachineMode.STARTING);

        state = run(state, 1, 2850);

        assertThat(state.mode()).isEqualTo(MachineMode.DRYER);
        assertThat(state.runningSince()).isEqualTo(at(0));
    }

    @Test
    void powerResumingResetsQuietTimer() {
        WasherDryerState state = run(WasherDryerState.off(), 0, 2000);
        state = run(state, 5, 80);
        state = run(state, 10, 3);
        state = run(state, 15, 60);
        state = run(state, 24, 3);

        assertThat(state.mode()).isEqualTo(MachineMode.WASHER);
        assertThat(state.quietSince()).isEqualTo(at(24));
    }

    @Test
    void runEndingWhileStartingIsNotRecordedAsFinished() {
        WasherDryerState state = run(WasherDryerState.off(), 0, 40);
        state = run(state, 1, 1);
        state = run(state, 2, 1);

        state = run(state, 11, 1);

        assertThat(state.mode()).isEqualTo(MachineMode.OFF);
        assertThat(state.lastFinished()).isNull();
    }

    @Test
    void unknownReadingChangesNothing() {
        WasherDryerState state = run(WasherDryerState.off(), 0, 2900);

        assertThat(WasherDryerClassifier.step(state, null, at(30), SETTINGS)).isEqualTo(state);
        assertThat(WasherDryerClassifier.step(state, Double.NaN, at(30), SETTINGS)).isEqualTo(state);
    }

    private static WasherDryerState run(WasherDryerState state, int minute, double watts) {
        return WasherDryerClassifier.step(state, watts, at(minute), SETTINGS);
    }

    private static LocalDateTime at(int minute) {
        return DAY.atTime(14, 0).plusMinutes(minute);
    }
}
