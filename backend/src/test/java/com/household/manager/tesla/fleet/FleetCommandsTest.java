package com.household.manager.tesla.fleet;

import com.household.manager.tesla.TeslaCommand;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class FleetCommandsTest {

    @Test
    void jederBefehlHatEinenFleetNamen() {
        for (TeslaCommand command : TeslaCommand.values()) {
            assertThat(FleetCommands.of(command).name()).isNotBlank();
        }
    }

    @Test
    void enteisenSchicktDenSchalter() {
        assertThat(FleetCommands.of(TeslaCommand.START_DEFROST).body()).isEqualTo(Map.of("on", true));
        assertThat(FleetCommands.of(TeslaCommand.STOP_DEFROST).body()).isEqualTo(Map.of("on", false));
        assertThat(FleetCommands.of(TeslaCommand.UNLOCK).name()).isEqualTo("door_unlock");
    }
}
