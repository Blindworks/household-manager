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
        return switch (command) {
            case LOCK -> new FleetCommand("door_lock", null);
            case UNLOCK -> new FleetCommand("door_unlock", null);
            case OPEN_CHARGE_PORT -> new FleetCommand("charge_port_door_open", null);
            case CLOSE_CHARGE_PORT -> new FleetCommand("charge_port_door_close", null);
            case START_CLIMATE -> new FleetCommand("auto_conditioning_start", null);
            case STOP_CLIMATE -> new FleetCommand("auto_conditioning_stop", null);
            case START_DEFROST -> new FleetCommand("set_preconditioning_max", Map.of("on", true));
            case STOP_DEFROST -> new FleetCommand("set_preconditioning_max", Map.of("on", false));
        };
    }
}
