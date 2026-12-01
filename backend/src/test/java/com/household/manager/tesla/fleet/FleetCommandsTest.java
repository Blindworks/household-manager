package com.household.manager.tesla.fleet;

import com.household.manager.tesla.TeslaCommand;
import com.household.manager.tesla.TeslaDestination;
import com.household.manager.tesla.TeslaException;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FleetCommandsTest {

    @Test
    void jederBefehlHatEinenFleetNamen() {
        for (TeslaCommand command : TeslaCommand.values()) {
            assertThat(command == TeslaCommand.CLOSE_WINDOWS
                    ? FleetCommands.of(command, 50.1, 8.7).name()
                    : FleetCommands.of(command, command.takesValue() ? 60 : null).name()).isNotBlank();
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

    @Test
    void trunksAndWindowsUseTheirFleetBodies() {
        assertThat(FleetCommands.of(TeslaCommand.OPEN_FRUNK).body()).isEqualTo(Map.of("which_trunk", "front"));
        assertThat(FleetCommands.of(TeslaCommand.TOGGLE_TRUNK).body()).isEqualTo(Map.of("which_trunk", "rear"));
        assertThat(FleetCommands.of(TeslaCommand.VENT_WINDOWS).body())
                .isEqualTo(Map.of("command", "vent", "lat", 0, "lon", 0));
        assertThat(FleetCommands.of(TeslaCommand.CLOSE_WINDOWS, 50.18, 8.73).body())
                .isEqualTo(Map.of("command", "close", "lat", 50.18, "lon", 8.73));
    }

    @Test
    void closingWindowsNeedsThePosition() {
        assertThatThrownBy(() -> FleetCommands.of(TeslaCommand.CLOSE_WINDOWS))
                .isInstanceOf(TeslaException.class);
    }

    @Test
    void ortWirdAlsGpsZielGeschickt() {
        FleetCommands.FleetCommand command = FleetCommands.navigation(
                TeslaDestination.ofCoordinates("Büro", 50.1, 8.7), 1000L);
        assertThat(command.name()).isEqualTo("navigation_gps_request");
        assertThat(command.body()).isEqualTo(Map.of("lat", 50.1, "lon", 8.7, "order", 0));
    }

    @Test
    void adresseWirdAlsShareIntentGeschickt() {
        FleetCommands.FleetCommand command = FleetCommands.navigation(
                TeslaDestination.ofAddress(" Hauptstr. 1, Bad Vilbel "), 1234L);
        assertThat(command.name()).isEqualTo("navigation_request");
        assertThat(command.body()).isEqualTo(Map.of(
                "type", "share_ext_content_raw",
                "locale", "de-DE",
                "timestamp_ms", "1234",
                "value", Map.of("android.intent.extra.TEXT", "Hauptstr. 1, Bad Vilbel")));
    }

    @Test
    void navigationBypassesTheSigningProxy() {
        assertThat(FleetCommands.navigation(TeslaDestination.ofCoordinates("Büro", 50.1, 8.7), 1L).unsigned()).isTrue();
        assertThat(FleetCommands.navigation(TeslaDestination.ofAddress("Hauptstr. 1"), 1L).unsigned()).isTrue();
        assertThat(FleetCommands.of(TeslaCommand.LOCK).unsigned()).isFalse();
    }
}
