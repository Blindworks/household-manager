package com.household.manager.tesla.fleet;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TeslaTelemetryMapperTest {

    private static final ObjectMapper JSON = new JsonMapper();
    private static final Instant NOW = Instant.parse("2026-11-29T10:00:00Z");
    private static final TeslaVehicleSnapshot BASE = TeslaVehicleSnapshot.builder()
            .vin("VIN").batteryLevel(50).locked(false).rangeKm(300.0).build();

    @Test
    void wandeltEinheitenUndEnumsUm() {
        Map<String, JsonNode> batch = batch(
                "BatteryLevel", "61.4",
                "RatedRange", "200",
                "DetailedChargeState", "\"DetailedChargeStateCharging\"",
                "TimeToFullCharge", "1.5",
                "Locked", "true",
                "HvacPower", "\"HvacPowerStateOn\"",
                "DefrostMode", "\"Off\"",
                "Gear", "\"ShiftStateD\"",
                "Location", "{\"latitude\":50.18,\"longitude\":8.73}");

        TeslaVehicleSnapshot result = TeslaTelemetryMapper.apply(BASE, batch, batch, NOW);

        assertThat(result.batteryLevel()).isEqualTo(61);
        assertThat(result.rangeKm()).isEqualTo(321.9);
        assertThat(result.chargingState()).isEqualTo("Charging");
        assertThat(result.pluggedIn()).isTrue();
        assertThat(result.minutesToFullCharge()).isEqualTo(90);
        assertThat(result.locked()).isTrue();
        assertThat(result.climateOn()).isTrue();
        assertThat(result.defrostOn()).isFalse();
        assertThat(result.shiftState()).isEqualTo("D");
        assertThat(result.latitude()).isEqualTo(50.18);
        assertThat(result.vehicleState()).isEqualTo("online");
        assertThat(result.measuredAt()).isEqualTo(NOW);
    }

    @Test
    void ungueltigeWerteLassenFeldUnveraendert() {
        Map<String, JsonNode> batch = batch("BatteryLevel", "null", "Locked", "\"invalid\"",
                "DetailedChargeState", "\"Unknown\"");

        TeslaVehicleSnapshot result = TeslaTelemetryMapper.apply(BASE, batch, batch, NOW);

        assertThat(result.batteryLevel()).isEqualTo(50);
        assertThat(result.locked()).isFalse();
        assertThat(result.chargingState()).isNull();
        assertThat(result.measuredAt()).isNull();
    }

    @Test
    void ladeleistungIstMaximumAusAcUndDc() {
        Map<String, JsonNode> latest = batch("ACChargingPower", "0", "DCChargingPower", "120.44");
        Map<String, JsonNode> batch = batch("ACChargingPower", "0");

        TeslaVehicleSnapshot result = TeslaTelemetryMapper.apply(BASE, batch, latest, NOW);

        assertThat(result.chargerPowerKw()).isEqualTo(120.4);
    }

    @Test
    void verbindungsstatusSetztFahrzeugzustand() {
        TeslaVehicleSnapshot offline = TeslaTelemetryMapper.apply(BASE,
                batch(TeslaTelemetryMapper.CONNECTIVITY, "{\"Status\":\"DISCONNECTED\"}"), Map.of(), NOW);
        assertThat(offline.vehicleState()).isEqualTo("offline");
    }

    @Test
    void geplantesLadenInSekundenOderMillisekunden() {
        assertThat(TeslaTelemetryMapper.apply(BASE, batch("ScheduledChargingStartTime", "1764403200"), Map.of(), NOW)
                .scheduledChargeAt()).isEqualTo(Instant.ofEpochSecond(1764403200));
        assertThat(TeslaTelemetryMapper.apply(BASE, batch("ScheduledChargingStartTime", "1764403200000"), Map.of(), NOW)
                .scheduledChargeAt()).isEqualTo(Instant.ofEpochSecond(1764403200));
    }

    private static Map<String, JsonNode> batch(String... pairs) {
        Map<String, JsonNode> map = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            try {
                map.put(pairs[i], JSON.readTree(pairs[i + 1]));
            } catch (Exception ex) {
                throw new IllegalArgumentException(ex);
            }
        }
        return map;
    }
}
