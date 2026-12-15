package com.household.manager.tesla.cost;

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

class TeslaCostSettingsServiceTest {

    private final ApplicationSettingsService settings = mock(ApplicationSettingsService.class);
    private final TeslaCostSettingsService service = new TeslaCostSettingsService(settings, mock(AuditService.class));

    @Test
    void readsStoredValues() {
        when(settings.getSettingsByCategory("TESLA_COST")).thenReturn(Map.of("home_price_per_kwh", "0.31",
                "supercharger_price_per_kwh", "0.52", "other_price_per_kwh", "", "ac_loss_percent", "12", "dc_loss_percent", "14", "fuel_price_per_liter", "1.799",
                "fuel_consumption_l_per_100km", "6.5"));
        assertThat(service.current()).isEqualTo(new TeslaCostSettingsService.Values(0.31, 0.52, null, 12, 14, 1.799, 6.5));
    }

    @Test
    void invalidValuesCountAsUnsetAndLossFallsBackToDefault() {
        when(settings.getSettingsByCategory("TESLA_COST"))
                .thenReturn(Map.of("home_price_per_kwh", "abc", "ac_loss_percent", "90", "dc_loss_percent", "-1", "fuel_price_per_liter", "9"));
        assertThat(service.current()).isEqualTo(new TeslaCostSettingsService.Values(null, null, null, 10, 12, null, null));
    }

    @Test
    void readingNeverThrows() {
        when(settings.getSettingsByCategory(anyString())).thenThrow(new IllegalStateException("db down"));
        assertThat(service.current()).isEqualTo(new TeslaCostSettingsService.Values(null, null, null, 10, 12, null, null));
    }

    @Test
    void rejectsOutOfRangeValues() {
        assertThatThrownBy(() -> service.update(3.0, null, null, null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.update(null, Double.NaN, null, null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.update(null, null, null, 31.0, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.update(null, null, null, null, 31.0, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.update(null, null, null, null, null, 0.1, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.update(null, null, null, null, null, null, 40.0))
                .isInstanceOf(IllegalArgumentException.class);
        verify(settings, never()).saveSettings(anyString(), any());
    }

    @Test
    void nullClearsAValue() {
        when(settings.getSettingsByCategory("TESLA_COST")).thenReturn(Map.of());
        service.update(0.3, null, 0.59, null, 13.0, 1.789, 6.5);
        verify(settings).saveSettings("TESLA_COST", Map.of("home_price_per_kwh", "0.3",
                "supercharger_price_per_kwh", "", "other_price_per_kwh", "0.59", "ac_loss_percent", "",
                "dc_loss_percent", "13.0", "fuel_price_per_liter", "1.789", "fuel_consumption_l_per_100km", "6.5"));
    }
}
