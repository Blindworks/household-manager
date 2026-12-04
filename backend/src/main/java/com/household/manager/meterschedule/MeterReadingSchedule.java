package com.household.manager.meterschedule;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;

/** The single rule for "when was the routine reading due". Pure, no state. */
public final class MeterReadingSchedule {

    private MeterReadingSchedule() {
    }

    /** Most recent due time at or before {@code now}. */
    public static LocalDateTime latestDue(LocalDateTime now, MeterReadingScheduleSettings settings) {
        LocalTime time = MeterReadingScheduleSettingsService.parseTime(settings.time());
        if (time == null) {
            time = MeterReadingScheduleSettingsService.parseTime(MeterReadingScheduleSettings.defaults().time());
        }
        LocalDateTime candidate = now.toLocalDate()
                .with(TemporalAdjusters.previousOrSame(settings.dayOfWeek()))
                .atTime(time);
        return candidate.isAfter(now) ? candidate.minusWeeks(1) : candidate;
    }
}
