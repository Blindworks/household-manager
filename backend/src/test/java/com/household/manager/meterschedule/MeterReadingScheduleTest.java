package com.household.manager.meterschedule;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class MeterReadingScheduleTest {

    private final MeterReadingScheduleSettings friday = MeterReadingScheduleSettings.defaults();

    @Test
    void beforeTheDueTimeOnFridayTheLastWeekIsDue() {
        assertThat(MeterReadingSchedule.latestDue(LocalDateTime.of(2026, 12, 4, 8, 59), friday))
                .isEqualTo(LocalDateTime.of(2026, 11, 27, 9, 0));
    }

    @Test
    void atTheDueTimeOnFridayThisWeekIsDue() {
        assertThat(MeterReadingSchedule.latestDue(LocalDateTime.of(2026, 12, 4, 9, 0), friday))
                .isEqualTo(LocalDateTime.of(2026, 12, 4, 9, 0));
    }

    @Test
    void laterInTheWeekTheLastFridayIsDue() {
        assertThat(MeterReadingSchedule.latestDue(LocalDateTime.of(2026, 12, 9, 18, 0), friday))
                .isEqualTo(LocalDateTime.of(2026, 12, 4, 9, 0));
    }
}
