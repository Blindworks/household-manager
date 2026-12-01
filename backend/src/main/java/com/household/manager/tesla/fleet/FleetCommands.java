package com.household.manager.tesla.fleet;

import com.household.manager.tesla.TeslaCommand;
import com.household.manager.tesla.TeslaDestination;
import com.household.manager.tesla.TeslaException;

import java.util.Map;

/** Fleet API command name and body for each command the dashboard offers. */
final class FleetCommands {

    record FleetCommand(String name, Map<String, Object> body) {

        /**
         * Sharing commands (navigation) are not signed: Tesla's vehicle-command proxy rejects
         * {@code navigation_gps_request} with {@code invalid_command} and only passes
         * {@code navigation_request} on to the REST API. They go straight to the Fleet API.
         */
        boolean unsigned() {
            return name.startsWith("navigation_");
        }
    }

    private FleetCommands() {
    }

    static FleetCommand of(TeslaCommand command) {
        return build(command, null, null, null);
    }

    /** {@code value} is the already validated value of commands that take one (limit %, amps, minutes). */
    static FleetCommand of(TeslaCommand command, Integer value) {
        return build(command, value, null, null);
    }

    /**
     * Closing windows needs the position of the car ({@code lat}/{@code lon}, Tesla checks the user is
     * near it); venting accepts 0/0.
     *
     * @throws TeslaException for {@link TeslaCommand#CLOSE_WINDOWS} without a known position
     */
    static FleetCommand of(TeslaCommand command, Double latitude, Double longitude) {
        return build(command, null, latitude, longitude);
    }

    /**
     * Navigation destination: coordinates go as {@code navigation_gps_request}, an address as
     * {@code navigation_request} (Android share intent, as the Tesla app sends it). Body shapes from
     * Tesla's Fleet API docs, never run against a real car.
     */
    static FleetCommand navigation(TeslaDestination destination, long timestampMs) {
        if (destination.hasCoordinates()) {
            return new FleetCommand("navigation_gps_request",
                    Map.of("lat", destination.latitude(), "lon", destination.longitude(), "order", 0));
        }
        return new FleetCommand("navigation_request", Map.of(
                "type", "share_ext_content_raw",
                "locale", "de-DE",
                "timestamp_ms", String.valueOf(timestampMs),
                "value", Map.of("android.intent.extra.TEXT", destination.address())));
    }

    private static FleetCommand build(TeslaCommand command, Integer value, Double latitude, Double longitude) {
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
            case OPEN_FRUNK -> new FleetCommand("actuate_trunk", Map.of("which_trunk", "front"));
            case TOGGLE_TRUNK -> new FleetCommand("actuate_trunk", Map.of("which_trunk", "rear"));
            case VENT_WINDOWS -> new FleetCommand("window_control", Map.of("command", "vent", "lat", 0, "lon", 0));
            case CLOSE_WINDOWS -> {
                if (latitude == null || longitude == null) {
                    throw new TeslaException("Position des Autos unbekannt – Fenster lassen sich nicht schließen.");
                }
                yield new FleetCommand("window_control",
                        Map.of("command", "close", "lat", latitude, "lon", longitude));
            }
        };
    }

    private static int required(Integer value) {
        if (value == null) {
            throw new IllegalArgumentException("Command value missing");
        }
        return value;
    }
}
