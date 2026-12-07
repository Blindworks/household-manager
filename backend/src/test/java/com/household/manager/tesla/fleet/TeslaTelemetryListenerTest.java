package com.household.manager.tesla.fleet;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.function.UnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class TeslaTelemetryListenerTest {

    private final TeslaVehicleService vehicleService = mock(TeslaVehicleService.class);
    private final TeslaTelemetryListener listener = new TeslaTelemetryListener(new TeslaFleetProperties(),
            vehicleService, new JsonMapper(),
            Clock.fixed(Instant.parse("2026-11-29T10:00:00Z"), ZoneId.of("Europe/Berlin")));

    @AfterEach
    void tearDown() {
        listener.stop();
    }

    @Test
    @SuppressWarnings("unchecked")
    void fasstSignaleEinesAutosZusammen() {
        listener.handle("tesla/VIN1/v/BatteryLevel", "70");
        listener.handle("tesla/VIN1/v/Locked", "true");
        listener.handle("tesla/VIN1/connectivity", "{\"Status\":\"CONNECTED\"}");

        listener.flush("VIN1");

        ArgumentCaptor<UnaryOperator<TeslaVehicleSnapshot>> captor = ArgumentCaptor.forClass(UnaryOperator.class);
        verify(vehicleService).applyTelemetry(org.mockito.ArgumentMatchers.eq("VIN1"), captor.capture());
        TeslaVehicleSnapshot result = captor.getValue().apply(TeslaVehicleSnapshot.builder().vin("VIN1").build());
        assertThat(result.batteryLevel()).isEqualTo(70);
        assertThat(result.locked()).isTrue();
        assertThat(result.vehicleState()).isEqualTo("online");
    }

    @Test
    void fremdeTopicsWerdenIgnoriert() {
        listener.handle("zigbee2mqtt/sensor", "{}");
        listener.handle("tesla/VIN1/alerts", "{}");

        listener.flush("VIN1");

        verify(vehicleService, never()).applyTelemetry(anyString(), any());
    }
}
