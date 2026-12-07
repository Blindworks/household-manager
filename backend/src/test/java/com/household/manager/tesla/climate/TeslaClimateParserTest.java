package com.household.manager.tesla.climate;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TeslaClimateParserTest {

    private final ObjectMapper mapper = new JsonMapper();

    @Test
    void readsAllClimateFields() throws Exception {
        TeslaClimateState state = TeslaClimateParser.parse(mapper.readTree("""
                {"climate_state": {
                  "driver_temp_setting": 21.5, "passenger_temp_setting": 20.0,
                  "min_avail_temp": 15.0, "max_avail_temp": 28.0,
                  "seat_heater_left": 3, "seat_heater_right": 0,
                  "seat_heater_rear_left": 1, "seat_heater_rear_center": 0, "seat_heater_rear_right": 2,
                  "seat_fan_front_left": 0, "seat_fan_front_right": 1,
                  "steering_wheel_heater": true, "climate_keeper_mode": "dog",
                  "cabin_overheat_protection": "FanOnly", "cop_activation_temperature": "Medium",
                  "bioweapon_mode": false},
                 "vehicle_config": {"rear_seat_heaters": 1, "has_seat_cooling": false}}
                """));

        assertThat(state.driverTemp()).isEqualTo(21.5);
        assertThat(state.passengerTemp()).isEqualTo(20.0);
        assertThat(state.seatHeaterFrontLeft()).isEqualTo(3);
        assertThat(state.seatHeaterRearRight()).isEqualTo(2);
        assertThat(state.seatCoolerFrontRight()).isEqualTo(1);
        assertThat(state.steeringWheelHeater()).isTrue();
        assertThat(state.climateKeeperMode()).isEqualTo("DOG");
        assertThat(state.cabinOverheatProtection()).isEqualTo("FAN_ONLY");
        assertThat(state.copTemperature()).isEqualTo("MEDIUM");
        assertThat(state.bioweaponMode()).isFalse();
        assertThat(state.hasRearSeatHeaters()).isTrue();
        assertThat(state.hasSeatCooling()).isFalse();
    }

    @Test
    void missingFieldsStayNullAndUnknownModesAreDropped() throws Exception {
        TeslaClimateState state = TeslaClimateParser.parse(mapper.readTree("""
                {"climate_state": {"inside_temp": 6.5, "climate_keeper_mode": "party"}}
                """));

        assertThat(state.driverTemp()).isNull();
        assertThat(state.seatHeaterFrontLeft()).isNull();
        assertThat(state.climateKeeperMode()).isNull();
        assertThat(state.hasRearSeatHeaters()).isNull();
    }

    @Test
    void noClimateStateGivesNull() throws Exception {
        assertThat(TeslaClimateParser.parse(mapper.readTree("{\"vin\": \"X\"}"))).isNull();
    }
}
