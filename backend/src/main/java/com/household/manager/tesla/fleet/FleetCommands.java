package com.household.manager.tesla.fleet;

import com.household.manager.tesla.TeslaCommand;

import java.util.Map;

/** Fleet API command name and body for each command the dashboard offers. */
final class FleetCommands {

    record FleetCommand(String name, Map<String, Object> body) {
    }

    private FleetCommands() {
    }

    static FleetCommand of(TeslaCommand command) {
        return of(command, null);
    }

    /** {@code value} is the already validated value of commands that take one (limit %, amps, minutes). */
    static FleetCommand of(TeslaCommand command, Integer value) {
        return switch (command) {
            case LOCK -> new FleetCommand("door_lock", null);
            case UNLOCK -> new FleetCommand("door_unlock", null);
            case OPEN_CHARGE_PORT -> new FleetCommand("charge_port_door_open", null);
            case CLOSE_CHARGE_PORT -> new FleetCommand("charge_port_door_close", null);
            case START_CLIMATE -> new FleetCommand("auto_conditioning_start", null);
            case STOP_CLIMATE -> new FleetCommand("auto_conditioning_stop", null);
            case START_DEFROST -> new FleetCommand("set_preconditioning_max", Map.of("on", true));
            case STOP_DEFROST -> new FleetCommand("set_preconditioning_max", Map.of("on", false));
            case START_CHARGING -> new FleetCommand("charge_start", null);
            case STOP_CHARGING -> new FleetCommand("charge_stop", null);
            case SET_CHARGE_LIMIT -> new FleetCommand("set_charge_limit", Map.of("percent", required(value)));
            case SET_CHARGING_AMPS -> new FleetCommand("set_charging_amps", Map.of("charging_amps", required(value)));
            case SET_SCHEDULED_CHARGING -> new FleetCommand("set_scheduled_charging",
                    Map.of("enable", true, "time", required(value)));
            case CANCEL_SCHEDULED_CHARGING -> new FleetCommand("set_scheduled_charging",
                    Map.of("enable", false, "time", 0));
            case ENABLE_SENTRY -> new FleetCommand("set_sentry_mode", Map.of("on", true));
            case DISABLE_SENTRY -> new FleetCommand("set_sentry_mode", Map.of("on", false));
        };
    }

    private static int required(Integer value) {
        if (value == null) {
            throw new IllegalArgumentException("Command value missing");
        }
        return value;
    }
}
