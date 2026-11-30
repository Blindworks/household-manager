package com.household.manager.tesla;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Die Fixture ist nach der Tessie-Dokumentation gebaut, keine aufgezeichnete Antwort
 * (kein Tessie-Zugang beim Bau).
 */
class TessieStateParserTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void liestAkkuReichweiteUndLadezustand() throws Exception {
        TeslaVehicleSnapshot snapshot = TessieStateParser.parse(fixture(), "FALLBACK");
        assertThat(snapshot.optionCodes()).isEqualTo("AD15,MDL3,PPSW,W40B");
        assertThat(snapshot.wheelType()).isEqualTo("Pinwheel18");

        assertThat(snapshot.vin()).isEqualTo("5YJ3E7EB2NF000001");
        assertThat(snapshot.displayName()).isEqualTo("Blitz");
        assertThat(snapshot.batteryLevel()).isEqualTo(55);
        assertThat(snapshot.rangeKm()).isEqualTo(275.7);
        assertThat(snapshot.chargingState()).isEqualTo("Charging");
        assertThat(snapshot.isCharging()).isTrue();
        assertThat(snapshot.pluggedIn()).isTrue();
        assertThat(snapshot.chargePortOpen()).isTrue();
        assertThat(snapshot.locked()).isTrue();
        assertThat(snapshot.sentryMode()).isTrue();
        assertThat(snapshot.climateOn()).isFalse();
        assertThat(snapshot.defrostOn()).isFalse();
        assertThat(snapshot.shiftState()).isNull();
        assertThat(snapshot.measuredAt()).isEqualTo(Instant.ofEpochMilli(1764228000000L));
        assertThat(snapshot.heading()).isEqualTo(274);
        assertThat(snapshot.positionAt()).isEqualTo(Instant.ofEpochSecond(1764230340L));
        assertThat(snapshot.odometerKm()).isEqualTo(22686.1);
        assertThat(snapshot.softwareVersion()).isEqualTo("2026.38.4");
        assertThat(snapshot.softwareUpdateVersion()).isEqualTo("2026.44.1");
        assertThat(snapshot.softwareUpdateStatus()).isEqualTo("available");
    }

    @Test
    void aBlankSoftwareVersionIsNull() {
        assertThat(TessieStateParser.softwareVersion("  ")).isNull();
        assertThat(TessieStateParser.softwareVersion("2026.38.4")).isEqualTo("2026.38.4");
    }

    @Test
    void readsDoorsTrunksAndWindows() throws Exception {
        TeslaOpenings openings = TessieStateParser.parse(fixture(), "FALLBACK").openings();

        assertThat(openings.driverFrontDoor()).isFalse();
        assertThat(openings.passengerFrontDoor()).isTrue();
        assertThat(openings.frunk()).isFalse();
        assertThat(openings.trunk()).isTrue();
        assertThat(openings.driverRearWindow()).isTrue();
        assertThat(openings.driverFrontWindow()).isFalse();
        assertThat(openings.anyDoorOpen()).isTrue();
        assertThat(openings.anyWindowOpen()).isTrue();
    }

    @Test
    void noOpeningsWithoutVehicleState() throws Exception {
        assertThat(TessieStateParser.parse(mapper.readTree("{}"), "VIN1").openings()).isNull();
    }

    @Test
    void geplantesLadenNurWennEsAnsteht() throws Exception {
        JsonNode state = fixture();
        ((com.fasterxml.jackson.databind.node.ObjectNode) state.path("charge_state"))
                .put("scheduled_charging_start_time", 1764291600L)
                .put("scheduled_charging_pending", true);

        TeslaVehicleSnapshot snapshot = TessieStateParser.parse(state, "FALLBACK");

        assertThat(snapshot.scheduledChargeAt()).isEqualTo(Instant.ofEpochSecond(1764291600L));
    }

    @Test
    void liestLadedetails() throws Exception {
        JsonNode state = fixture();
        ((com.fasterxml.jackson.databind.node.ObjectNode) state.path("charge_state"))
                .put("charge_current_request", 16)
                .put("charge_current_request_max", 16)
                .put("charger_voltage", 229)
                .put("charger_actual_current", 16)
                .put("charger_phases", 3)
                .put("charge_energy_added", 12.34)
                .put("charge_miles_added_rated", 50.0)
                .put("fast_charger_present", false)
                .put("charge_limit_soc_min", 50)
                .put("charge_limit_soc_max", 100)
                .put("scheduled_charging_start_time_app", 120);

        TeslaChargeDetails charge = TessieStateParser.parse(state, "X").charge();

        assertThat(charge.chargeCurrentRequest()).isEqualTo(16);
        assertThat(charge.chargerVoltage()).isEqualTo(229);
        assertThat(charge.chargerPhases()).isEqualTo(3);
        assertThat(charge.energyAddedKwh()).isEqualTo(12.34);
        assertThat(charge.rangeAddedKm()).isEqualTo(80.5);
        assertThat(charge.fastChargerPresent()).isFalse();
        assertThat(charge.scheduledChargingMode()).isEqualTo("Off");
        assertThat(charge.scheduledChargingMinutes()).isEqualTo(120);
    }

    @Test
    void fehlendeFelderBleibenNullStattNull() throws Exception {
        TeslaVehicleSnapshot snapshot = TessieStateParser.parse(mapper.readTree("{}"), "VIN1");

        assertThat(snapshot.vin()).isEqualTo("VIN1");
        assertThat(snapshot.batteryLevel()).isNull();
        assertThat(snapshot.rangeKm()).isNull();
        assertThat(snapshot.pluggedIn()).isNull();
        assertThat(snapshot.defrostOn()).isNull();
        assertThat(snapshot.sentryMode()).isNull();
        assertThat(snapshot.scheduledChargeAt()).isNull();
        assertThat(snapshot.charge()).isNull();
    }

    @Test
    void maxDefrostZaehltAlsEnteisen() throws Exception {
        JsonNode state = fixture();
        ((com.fasterxml.jackson.databind.node.ObjectNode) state.path("climate_state")).put("defrost_mode", 2);

        assertThat(TessieStateParser.parse(state, "X").defrostOn()).isTrue();
    }

    @Test
    void abgestecktIstNichtEingesteckt() throws Exception {
        JsonNode state = fixture();
        ((com.fasterxml.jackson.databind.node.ObjectNode) state.path("charge_state"))
                .put("charging_state", "Disconnected");

        TeslaVehicleSnapshot snapshot = TessieStateParser.parse(state, "X");

        assertThat(snapshot.pluggedIn()).isFalse();
        assertThat(snapshot.isCharging()).isFalse();
    }

    private JsonNode fixture() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/tesla/state.json")) {
            return mapper.readTree(in);
        }
    }
}
