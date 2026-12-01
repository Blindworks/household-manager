package com.household.manager.tesla;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.household.manager.service.ApplicationSettingsService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeslaLastStateStoreTest {

    private final ApplicationSettingsService settings = mock(ApplicationSettingsService.class);
    private final TeslaLastStateStore store =
            new TeslaLastStateStore(settings, new ObjectMapper().registerModule(new JavaTimeModule()));

    @Test
    void savedStateReadsBack() {
        TeslaVehicleSnapshot car = TeslaVehicleSnapshot.builder().vin("VIN1").batteryLevel(96).rangeKm(390.0)
                .carType("model3").locked(true).measuredAt(Instant.parse("2026-12-01T15:00:00Z")).build();
        Instant polledAt = Instant.parse("2026-12-01T15:01:00Z");

        store.save(car, polledAt, true);
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(settings).saveSetting(eq(TeslaLastStateStore.CATEGORY), eq(TeslaLastStateStore.KEY), json.capture());
        when(settings.getSettingsByCategory(TeslaLastStateStore.CATEGORY))
                .thenReturn(Map.of(TeslaLastStateStore.KEY, json.getValue()));

        TeslaLastStateStore.StoredState loaded = store.load().orElseThrow();
        assertThat(loaded.vehicle()).isEqualTo(car);
        assertThat(loaded.polledAt()).isEqualTo(polledAt);
        assertThat(loaded.atHome()).isTrue();
    }

    @Test
    void brokenOrMissingDataIsEmptyAndNeverThrows() {
        when(settings.getSettingsByCategory(TeslaLastStateStore.CATEGORY))
                .thenReturn(Map.of(TeslaLastStateStore.KEY, "{kaputt"));
        assertThat(store.load()).isEmpty();

        when(settings.getSettingsByCategory(TeslaLastStateStore.CATEGORY)).thenThrow(new RuntimeException("db"));
        assertThat(store.load()).isEmpty();

        doThrow(new RuntimeException("db")).when(settings).saveSetting(anyString(), anyString(), anyString());
        store.save(TeslaVehicleSnapshot.builder().vin("VIN1").build(), Instant.now(), null);
    }
}
