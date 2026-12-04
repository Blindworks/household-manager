package com.household.manager.meterschedule;

import com.household.manager.audit.AuditService;
import com.household.manager.service.ApplicationSettingsService;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MeterReadingScheduleSettingsServiceTest {

    private final ApplicationSettingsService settings = mock(ApplicationSettingsService.class);
    private final AuditService audit = mock(AuditService.class);
    private final MeterReadingScheduleSettingsService service =
            new MeterReadingScheduleSettingsService(settings, audit);

    @Test
    void emptyCategoryGivesDefaults() {
        when(settings.getSettingsByCategory("METER_READING_SCHEDULE")).thenReturn(Map.of());

        assertThat(service.current()).isEqualTo(MeterReadingScheduleSettings.defaults());
    }

    @Test
    void readErrorGivesDefaults() {
        when(settings.getSettingsByCategory(any())).thenThrow(new RuntimeException("db down"));

        assertThat(service.current()).isEqualTo(MeterReadingScheduleSettings.defaults());
    }

    @Test
    void brokenValuesFallBackOneByOne() {
        when(settings.getSettingsByCategory("METER_READING_SCHEDULE"))
                .thenReturn(Map.of("day_of_week", "SATURDAY", "time", "25:99", "remind_gas", "false"));

        MeterReadingScheduleSettings read = service.current();

        assertThat(read.dayOfWeek()).isEqualTo(DayOfWeek.SATURDAY);
        assertThat(read.time()).isEqualTo("09:00");
        assertThat(read.remindGas()).isFalse();
        assertThat(read.remindWater()).isTrue();
    }

    @Test
    void updateNormalizesAndSaves() {
        MeterReadingScheduleSettings saved = service.update(new MeterReadingScheduleSettings(
                DayOfWeek.FRIDAY, "8:30", true, " sensor.x_energy ", true, false));

        assertThat(saved.time()).isEqualTo("08:30");
        assertThat(saved.electricityEntityId()).isEqualTo("sensor.x_energy");
        verify(settings).saveSettings(eq("METER_READING_SCHEDULE"), anyMap());
        verify(audit).record(eq("meter-reading.schedule.update"), any());
    }

    @Test
    void updateRejectsInvalidTimeAndEntity() {
        assertThatThrownBy(() -> service.update(new MeterReadingScheduleSettings(
                DayOfWeek.FRIDAY, "9 Uhr", true, "sensor.x", true, true)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.update(new MeterReadingScheduleSettings(
                DayOfWeek.FRIDAY, "09:00", true, "switch.x", true, true)))
                .isInstanceOf(IllegalArgumentException.class);
        verify(settings, never()).saveSettings(any(), anyMap());
    }
}
