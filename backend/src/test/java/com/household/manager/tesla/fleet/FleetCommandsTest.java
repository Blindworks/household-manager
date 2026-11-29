package com.household.manager.tesla.fleet;

import com.household.manager.tesla.TeslaCommand;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class FleetCommandsTest {

    @Test
    void jederBefehlHatEinenFleetNamen() {
        for (TeslaCommand command : TeslaCommand.values()) {
            assertThat(FleetCommands.of(command, command.takesValue() ? 60 : null).name()).isNotBlank();
        }
    }

    @Test
    void enteisenSchicktDenSchalter() {
        assertThat(FleetCommands.of(TeslaCommand.START_DEFROST).body()).isEqualTo(Map.of("on", true));
        assertThat(FleetCommands.of(TeslaCommand.STOP_DEFROST).body()).isEqualTo(Map.of("on", false));
        assertThat(FleetCommands.of(TeslaCommand.UNLOCK).name()).isEqualTo("door_unlock");
    }

    @Test
    void ladebefehleSchickenIhrenWert() {
        assertThat(FleetCommands.of(TeslaCommand.START_CHARGING).name()).isEqualTo("charge_start");
        assertThat(FleetCommands.of(TeslaCommand.STOP_CHARGING).name()).isEqualTo("charge_stop");
        assertThat(FleetCommands.of(TeslaCommand.SET_CHARGE_LIMIT, 80).body()).isEqualTo(Map.of("percent", 80));
        assertThat(FleetCommands.of(TeslaCommand.SET_CHARGING_AMPS, 16).body())
                .isEqualTo(Map.of("charging_amps", 16));
        assertThat(FleetCommands.of(TeslaCommand.SET_SCHEDULED_CHARGING, 120).body())
                .isEqualTo(Map.of("enable", true, "time", 120));
        assertThat(FleetCommands.of(TeslaCommand.CANCEL_SCHEDULED_CHARGING).body())
                .isEqualTo(Map.of("enable", false, "time", 0));
    }

    @Test
    void sentryModeSendsTheSwitch() {
        assertThat(FleetCommands.of(TeslaCommand.ENABLE_SENTRY))
                .isEqualTo(new FleetCommands.FleetCommand("set_sentry_mode", Map.of("on", true)));
        assertThat(FleetCommands.of(TeslaCommand.DISABLE_SENTRY))
                .isEqualTo(new FleetCommands.FleetCommand("set_sentry_mode", Map.of("on", false)));
    }
}
