package com.household.manager.tesla.battery;

import com.household.manager.audit.AuditService;
import com.household.manager.service.ApplicationSettingsService;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeslaBatterySettingsServiceTest {

    private final ApplicationSettingsService settings = mock(ApplicationSettingsService.class);
    private final TeslaBatterySettingsService service = new TeslaBatterySettingsService(settings, mock(AuditService.class));

    @Test
    void readsStoredValues() {
        when(settings.getSettingsByCategory("TESLA_BATTERY"))
                .thenReturn(Map.of("original_capacity_kwh", "75.0", "original_max_range_km", "491"));
        assertThat(service.current()).isEqualTo(new TeslaBatterySettingsService.Values(75.0, 491.0));
    }

    @Test
    void invalidOrEmptyValuesCountAsUnset() {
        when(settings.getSettingsByCategory("TESLA_BATTERY"))
                .thenReturn(Map.of("original_capacity_kwh", "abc", "original_max_range_km", ""));
        assertThat(service.current()).isEqualTo(new TeslaBatterySettingsService.Values(null, null));
    }

    @Test
    void readingNeverThrows() {
        when(settings.getSettingsByCategory(anyString())).thenThrow(new IllegalStateException("db down"));
        assertThat(service.current()).isEqualTo(new TeslaBatterySettingsService.Values(null, null));
    }

    @Test
    void rejectsOutOfRangeValues() {
        assertThatThrownBy(() -> service.update(500.0, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.update(null, Double.NaN)).isInstanceOf(IllegalArgumentException.class);
        verify(settings, never()).saveSettings(anyString(), any());
    }

    @Test
    void nullClearsAValue() {
        when(settings.getSettingsByCategory("TESLA_BATTERY")).thenReturn(Map.of());
        service.update(null, 491.0);
        verify(settings).saveSettings("TESLA_BATTERY",
                Map.of("original_capacity_kwh", "", "original_max_range_km", "491.0"));
    }
}
