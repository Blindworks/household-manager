package com.household.manager.tesla;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.household.manager.service.ApplicationSettingsService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import java.io.InputStream;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class TeslaLastStateRoundTripTest {
    @Test
    void fullSnapshotRoundTrips() throws Exception {
        ObjectMapper spring = JsonMapper.builder().build();
        JsonNode state;
        try (InputStream in = getClass().getResourceAsStream("/tesla/state.json")) {
            state = spring.readTree(in);
        }
        TeslaVehicleSnapshot car = TessieStateParser.parse(state, "VIN1");
        ApplicationSettingsService settings = mock(ApplicationSettingsService.class);
        TeslaLastStateStore store = new TeslaLastStateStore(settings, spring);
        store.save(car, Instant.now(), true);
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(settings).saveSetting(eq(TeslaLastStateStore.CATEGORY), eq(TeslaLastStateStore.KEY), json.capture());
        when(settings.getSettingsByCategory(TeslaLastStateStore.CATEGORY)).thenReturn(Map.of(TeslaLastStateStore.KEY, json.getValue()));
        assertThat(store.load().orElseThrow().vehicle()).isEqualTo(car);
    }
}
