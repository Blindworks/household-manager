package com.household.manager.tesla.tires;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class TeslaTirePressureTest {

    private final ObjectMapper mapper = new JsonMapper();

    @Test
    void parsesPressuresRecommendationWarningsAndNewestTime() throws Exception {
        TeslaTirePressure tires = TeslaTirePressure.parse(mapper.readTree("""
                {"tpms_pressure_fl": 2.875, "tpms_pressure_fr": 2.9, "tpms_pressure_rl": 2.85,
                 "tpms_pressure_rr": "2.4", "tpms_rcp_front_value": 2.9, "tpms_rcp_rear_value": 2.9,
                 "tpms_soft_warning_rr": true, "tpms_hard_warning_fl": false,
                 "tpms_last_seen_pressure_time_fl": 1764228000, "tpms_last_seen_pressure_time_rr": 1764228600}
                """));

        assertThat(tires.frontLeft()).isEqualTo(2.88);
        assertThat(tires.frontRight()).isEqualTo(2.9);
        assertThat(tires.rearRight()).isEqualTo(2.4);
        assertThat(tires.recommended(TirePosition.RL)).isEqualTo(2.9);
        assertThat(tires.teslaWarnings()).containsExactly(TirePosition.RR);
        assertThat(tires.measuredAt()).isEqualTo(Instant.ofEpochSecond(1764228600));
    }

    @Test
    void noPressureMeansNoReading() throws Exception {
        assertThat(TeslaTirePressure.parse(mapper.readTree("{\"locked\": true}"))).isNull();
        assertThat(TeslaTirePressure.parse(mapper.readTree("{\"tpms_pressure_fl\": 0}"))).isNull();
        assertThat(TeslaTirePressure.parse(mapper.missingNode())).isNull();
    }
}
