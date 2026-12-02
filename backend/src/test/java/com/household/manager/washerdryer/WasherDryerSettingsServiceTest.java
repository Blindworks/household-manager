package com.household.manager.washerdryer;

import com.household.manager.audit.AuditService;
import com.household.manager.service.ApplicationSettingsService;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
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

class WasherDryerSettingsServiceTest {

    private final ApplicationSettingsService settings = mock(ApplicationSettingsService.class);
    private final AuditService audit = mock(AuditService.class);
    private final WasherDryerSettingsService service = new WasherDryerSettingsService(settings, audit);

    @Test
    void emptyCategoryGivesDefaults() {
        when(settings.getSettingsByCategory("WASHER_DRYER")).thenReturn(Map.of());

        assertThat(service.current()).isEqualTo(WasherDryerSettings.defaults());
    }

    @Test
    void readErrorGivesDefaults() {
        when(settings.getSettingsByCategory(any())).thenThrow(new RuntimeException("db down"));

        assertThat(service.current()).isEqualTo(WasherDryerSettings.defaults());
    }

    @Test
    void storedValuesAreRead() {
        Map<String, String> raw = new HashMap<>();
        raw.put("enabled", "false");
        raw.put("dryer_watts", "2400");
        raw.put("off_minutes", "15");
        raw.put("start_watts", "kaputt");
        when(settings.getSettingsByCategory("WASHER_DRYER")).thenReturn(raw);

        WasherDryerSettings read = service.current();

        assertThat(read.enabled()).isFalse();
        assertThat(read.dryerWatts()).isEqualTo(2400);
        assertThat(read.offMinutes()).isEqualTo(15);
        assertThat(read.startWatts()).isEqualTo(20);
    }

    @Test
    void inconsistentStoredThresholdsFallBackToDefaults() {
        when(settings.getSettingsByCategory("WASHER_DRYER")).thenReturn(Map.of("off_watts", "50", "start_watts", "30"));

        assertThat(service.current().offWatts()).isEqualTo(5);
        assertThat(service.current().startWatts()).isEqualTo(20);
    }

    @Test
    void updateSavesAndAudits() {
        WasherDryerSettings input = new WasherDryerSettings(true, " sensor.x_power ", 25, 2600, 4, 12, 4);

        WasherDryerSettings saved = service.update(input);

        assertThat(saved.powerEntityId()).isEqualTo("sensor.x_power");
        verify(settings).saveSettings(eq("WASHER_DRYER"), anyMap());
        verify(audit).record(eq("washer-dryer.settings.update"), any());
    }

    @Test
    void updateRejectsInvalidValues() {
        assertThatThrownBy(() -> service.update(new WasherDryerSettings(true, "switch.x", 20, 2500, 5, 10, 3)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.update(new WasherDryerSettings(true, "sensor.x", 20, 2500, 30, 10, 3)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.update(new WasherDryerSettings(true, "sensor.x", Double.NaN, 2500, 5, 10, 3)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.update(new WasherDryerSettings(true, "sensor.x", 20, 2500, 5, 0, 3)))
                .isInstanceOf(IllegalArgumentException.class);
        verify(settings, never()).saveSettings(any(), anyMap());
    }
}
