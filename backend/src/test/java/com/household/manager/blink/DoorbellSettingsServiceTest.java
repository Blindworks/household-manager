package com.household.manager.blink;

import com.household.manager.audit.AuditService;
import com.household.manager.service.ApplicationSettingsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DoorbellSettingsServiceTest {

    private final ApplicationSettingsService settings = mock(ApplicationSettingsService.class);
    private final AuditService audit = mock(AuditService.class);
    private final DoorbellSettingsService service = new DoorbellSettingsService(settings, audit);

    @Test
    void readsStoredValues() {
        when(settings.getSettingsByCategory("DOORBELL"))
                .thenReturn(Map.of("enabled", "false", "display_seconds", "90"));
        assertThat(service.current()).isEqualTo(new DoorbellSettings(false, 90));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "abc", "5", "9999"})
    void unusableDurationFallsBackToTheDefault(String stored) {
        when(settings.getSettingsByCategory("DOORBELL")).thenReturn(Map.of("display_seconds", stored));
        assertThat(service.current()).isEqualTo(DoorbellSettings.defaults());
    }

    @Test
    void readingNeverThrows() {
        when(settings.getSettingsByCategory(any())).thenThrow(new IllegalStateException("db"));
        assertThat(service.current()).isEqualTo(DoorbellSettings.defaults());
    }

    @Test
    void savesAndAudits() {
        service.update(new DoorbellSettings(true, 45));
        verify(settings).saveSettings("DOORBELL", Map.of("enabled", "true", "display_seconds", "45"));
        verify(audit).record(eq("doorbell.settings.update"), any());
    }

    @ParameterizedTest
    @ValueSource(ints = {14, 301})
    void refusesDurationOutsideTheRange(int seconds) {
        assertThatThrownBy(() -> service.update(new DoorbellSettings(true, seconds)))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(settings);
    }
}
