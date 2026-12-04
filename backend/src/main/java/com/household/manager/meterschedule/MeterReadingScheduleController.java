package com.household.manager.meterschedule;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Reminder (readable for everybody via the generic {@code GET /v1/**} rule) and admin
 * settings (ADMIN via the method-less {@code /v1/admin/**} matcher) of the weekly routine.
 */
@RestController
@RequiredArgsConstructor
public class MeterReadingScheduleController {

    private final MeterReadingScheduleSettingsService settingsService;
    private final MeterReadingRoutineService routineService;

    /** Literal segment, wins over {@code /v1/meter-readings/{type}}. */
    @GetMapping("/v1/meter-readings/reminder")
    public MeterReadingReminder reminder() {
        return routineService.reminder();
    }

    @GetMapping("/v1/admin/meter-reading-schedule/settings")
    public MeterReadingScheduleSettings getSettings() {
        return settingsService.current();
    }

    @PutMapping("/v1/admin/meter-reading-schedule/settings")
    public MeterReadingScheduleSettings updateSettings(@RequestBody MeterReadingScheduleSettings request) {
        return settingsService.update(request);
    }

    @GetMapping("/v1/admin/meter-reading-schedule/electricity")
    public ElectricityMeterValue electricity() {
        return routineService.electricityValue();
    }
}
