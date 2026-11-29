package com.household.manager.tesla.fleet;

import com.household.manager.tesla.climate.TeslaClimateAction;
import com.household.manager.tesla.climate.TeslaClimateCommand;
import com.household.manager.tesla.climate.TeslaSeat;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class FleetClimateCommandsTest {

    private static FleetCommands.FleetCommand of(TeslaClimateAction action, TeslaSeat seat, Integer level,
                                                 Double driver, Boolean on, String mode) {
        return FleetClimateCommands.of(new TeslaClimateCommand(action, seat, level, driver, null, on, mode).validate());
    }

    @Test
    void temperatureGoesToSetTemps() {
        FleetCommands.FleetCommand command = of(TeslaClimateAction.SET_TEMPERATURE, null, null, 22.0, null, null);

        assertThat(command.name()).isEqualTo("set_temps");
        assertThat(command.body()).isEqualTo(Map.of("driver_temp", 22.0, "passenger_temp", 22.0));
    }

    @Test
    void seatHeaterUsesProxySeatIndex() {
        assertThat(of(TeslaClimateAction.SEAT_HEATER, TeslaSeat.REAR_CENTER, 2, null, null, null).body())
                .isEqualTo(Map.of("seat_position", 4, "level", 2));
        assertThat(of(TeslaClimateAction.SEAT_HEATER, TeslaSeat.REAR_RIGHT, 1, null, null, null).body())
                .isEqualTo(Map.of("seat_position", 5, "level", 1));
    }

    @Test
    void seatCoolerLevelIsShiftedByOne() {
        assertThat(of(TeslaClimateAction.SEAT_COOLER, TeslaSeat.FRONT_RIGHT, 0, null, null, null).body())
                .isEqualTo(Map.of("seat_position", 2, "seat_cooler_level", 1));
    }

    @Test
    void modesMapToCarEnums() {
        assertThat(of(TeslaClimateAction.CLIMATE_KEEPER, null, null, null, null, "CAMP").body())
                .isEqualTo(Map.of("climate_keeper_mode", 3, "manual_override", false));
        assertThat(of(TeslaClimateAction.CABIN_OVERHEAT_PROTECTION, null, null, null, null, "FAN_ONLY").body())
                .isEqualTo(Map.of("on", true, "fan_only", true));
        assertThat(of(TeslaClimateAction.CABIN_OVERHEAT_PROTECTION, null, null, null, null, "OFF").body())
                .isEqualTo(Map.of("on", false, "fan_only", false));
        assertThat(of(TeslaClimateAction.COP_TEMPERATURE, null, null, null, null, "LOW").body())
                .isEqualTo(Map.of("cop_temp", 1));
    }

    @Test
    void everyActionHasAFleetCommand() {
        assertThat(of(TeslaClimateAction.STEERING_WHEEL_HEATER, null, null, null, true, null).name())
                .isEqualTo("remote_steering_wheel_heater_request");
        assertThat(of(TeslaClimateAction.BIOWEAPON_MODE, null, null, null, false, null).body())
                .isEqualTo(Map.of("on", false, "manual_override", false));
    }
}
