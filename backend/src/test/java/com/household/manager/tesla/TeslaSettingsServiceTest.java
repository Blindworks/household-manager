package com.household.manager.tesla;

import com.household.manager.audit.AuditService;
import com.household.manager.service.ApplicationSettingsService;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeslaSettingsServiceTest {

    private final ApplicationSettingsService settings = mock(ApplicationSettingsService.class);
    private final AuditService audit = mock(AuditService.class);
    private final TeslaSettingsService service = new TeslaSettingsService(settings, audit);

    @Test
    void lesenWirftNieUndNimmtDefaults() {
        when(settings.getSettingsByCategory("TESLA")).thenThrow(new RuntimeException("DB weg"));

        TeslaSettings current = service.current();

        assertThat(current.hasToken()).isFalse();
        assertThat(current.pollIntervalMinutes()).isEqualTo(5);
    }

    @Test
    void ungueltigesIntervallFaelltAufDefault() {
        when(settings.getSettingsByCategory("TESLA"))
                .thenReturn(Map.of("api_token", "abc", "poll_interval_minutes", "999"));

        TeslaSettings current = service.current();

        assertThat(current.hasToken()).isTrue();
        assertThat(current.pollIntervalMinutes()).isEqualTo(5);
    }

    @Test
    void tokenNullLaesstIhnUnveraendert() {
        when(settings.getSettingsByCategory("TESLA")).thenReturn(Map.of());

        service.update(null, "5yj3e7eb2nf000001", 10, null);

        verify(settings).saveSettings(eq("TESLA"), argThat(values ->
                !values.containsKey("api_token")
                        && "5YJ3E7EB2NF000001".equals(values.get("vin"))
                        && "10".equals(values.get("poll_interval_minutes"))));
        verify(audit).record(eq("tesla.settings.update"), anyString());
    }

    @Test
    void leererTokenEntferntIhn() {
        when(settings.getSettingsByCategory("TESLA")).thenReturn(Map.of());

        service.update("", null, 5, null);

        verify(settings).saveSettings(eq("TESLA"), argThat(values -> "".equals(values.get("api_token"))));
    }

    @Test
    void lehntFalscheVinUndIntervallAb() {
        assertThatThrownBy(() -> service.update(null, "ABC", 5, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.update(null, null, 0, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.update(null, null, 61, null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void bildadresseNurMitHttps() {
        when(settings.getSettingsByCategory("TESLA")).thenReturn(Map.of());

        service.update(null, null, 5, " https://static-assets.tesla.com/v1/compositor/?model=m3 ");

        verify(settings).saveSettings(eq("TESLA"), argThat(values ->
                "https://static-assets.tesla.com/v1/compositor/?model=m3".equals(values.get("image_url"))));
        assertThatThrownBy(() -> service.update(null, null, 5, "http://example.com/a.png"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.update(null, null, 5, "file:///etc/passwd"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void ungueltigeGespeicherteBildadresseFaelltAufAutomatisch() {
        when(settings.getSettingsByCategory("TESLA")).thenReturn(Map.of("image_url", "ftp://x"));

        assertThat(service.current().imageUrl()).isNull();
    }

    @Test
    void tokenStehtNieImToString() {
        assertThat(new TeslaSettings("geheim", null, 5).toString()).doesNotContain("geheim");
    }

    @Test
    void activePollingDefaultsAndNeverThrows() {
        when(settings.getSettingsByCategory("TESLA")).thenThrow(new RuntimeException("DB weg"));

        assertThat(service.activePolling()).isEqualTo(new TeslaActivePolling(2, 5));
    }

    @Test
    void activePollingReadsStoredValuesAndFallsBackPerValue() {
        when(settings.getSettingsByCategory("TESLA")).thenReturn(Map.of(
                "driving_poll_interval_minutes", "1", "charging_poll_interval_minutes", "0"));

        assertThat(service.activePolling()).isEqualTo(new TeslaActivePolling(1, 5));
    }

    @Test
    void updateActivePollingSavesOnlyGivenValues() {
        when(settings.getSettingsByCategory("TESLA")).thenReturn(Map.of());

        service.updateActivePolling(3, null);

        verify(settings).saveSettings(eq("TESLA"), argThat(values ->
                "3".equals(values.get("driving_poll_interval_minutes"))
                        && !values.containsKey("charging_poll_interval_minutes")));
        verify(audit).record(eq("tesla.settings.update"), anyString());
    }

    @Test
    void updateActivePollingRejectsOutOfRange() {
        assertThatThrownBy(() -> service.updateActivePolling(null, 61))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
