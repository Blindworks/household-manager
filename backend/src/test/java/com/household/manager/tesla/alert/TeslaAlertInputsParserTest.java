package com.household.manager.tesla.alert;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TeslaAlertInputsParserTest {

    @Test
    void readsExtraFieldsAndConvertsMiles() throws Exception {
        var raw = new JsonMapper().readTree("""
                {"vehicle_state":{"odometer":1000.0,"df":0,"pf":0,"dr":0,"pr":0,"ft":0,"rt":1,
                  "fd_window":0,"fp_window":2,"rd_window":0,"rp_window":0,
                  "tpms_pressure_fl":2.9,"tpms_pressure_fr":2.875,"tpms_pressure_rl":2.9,"tpms_pressure_rr":2.9,
                  "software_update":{"status":"available","version":"2026.44.1"}},
                 "drive_state":{"speed":62},
                 "climate_state":{"climate_keeper_mode":"dog"}}
                """);
        TeslaVehicleSnapshot vehicle = TeslaVehicleSnapshot.builder().vin("VIN").shiftState("D").build();

        TeslaAlertInputs in = TeslaAlertInputsParser.parse(vehicle, raw, false, null);

        assertThat(in.odometerKm()).isEqualTo(1609.3);
        assertThat(in.speedKmh()).isEqualTo(99.8);
        assertThat(in.openings()).containsExactly("Fenster vorne rechts", "Kofferraum");
        assertThat(in.softwareUpdateStatus()).isEqualTo("available");
        assertThat(in.climateKeeperMode()).isEqualTo("dog");
        assertThat(in.tirePressureBar()).containsExactly(2.9, 2.875, 2.9, 2.9);
        assertThat(in.driving()).isTrue();
    }

    @Test
    void withoutRawStateExtrasAreUnknown() {
        TeslaAlertInputs in = TeslaAlertInputsParser.parse(TeslaVehicleSnapshot.builder().vin("VIN").build(),
                null, null, null);
        assertThat(in.openings()).isNull();
        assertThat(in.odometerKm()).isNull();
        assertThat(in.softwareUpdateStatus()).isNull();
    }

    @Test
    void snapshotSoftwareAndChargeFieldsWinOverRawState() throws Exception {
        var raw = new JsonMapper().readTree("""
                {"vehicle_state":{"software_update":{"status":"","version":""}}}
                """);
        TeslaVehicleSnapshot vehicle = TeslaVehicleSnapshot.builder().vin("VIN").chargeLimit(80)
                .softwareVersion("2026.38.4").softwareUpdateStatus("available").softwareUpdateVersion("2026.44.1")
                .charge(com.household.manager.tesla.TeslaChargeDetails.builder()
                        .chargeCurrentRequest(32).chargeCurrentRequestMax(16).chargerActualCurrent(10).build())
                .build();

        TeslaAlertInputs in = TeslaAlertInputsParser.parse(vehicle, raw, null, null);

        assertThat(in.softwareVersion()).isEqualTo("2026.38.4");
        assertThat(in.softwareUpdateStatus()).isEqualTo("available");
        assertThat(in.softwareUpdateVersion()).isEqualTo("2026.44.1");
        assertThat(in.chargeCurrentTarget()).isEqualTo(16);
        assertThat(in.chargerActualCurrent()).isEqualTo(10);
        assertThat(in.chargeLimit()).isEqualTo(80);
    }
}
