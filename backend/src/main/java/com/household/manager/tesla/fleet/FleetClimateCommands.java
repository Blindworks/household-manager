package com.household.manager.tesla.fleet;

import com.household.manager.tesla.climate.TeslaClimateCommand;
import com.household.manager.tesla.climate.TeslaSeat;

import java.util.Map;

/**
 * Fleet API command name and body for each climate setting, as the vehicle-command proxy
 * ({@code pkg/proxy/command.go}) reads them. Expects a validated {@link TeslaClimateCommand}.
 */
final class FleetClimateCommands {

    private FleetClimateCommands() {
    }

    static FleetCommands.FleetCommand of(TeslaClimateCommand command) {
        return switch (command.action()) {
            case SET_TEMPERATURE -> new FleetCommands.FleetCommand("set_temps",
                    Map.of("driver_temp", command.driverTemp(), "passenger_temp", command.passengerTemp()));
            case SEAT_HEATER -> new FleetCommands.FleetCommand("remote_seat_heater_request",
                    Map.of("seat_position", heaterPosition(command.seat()), "level", command.level()));
            // The proxy subtracts 1 and the car adds it back: 1 = off … 4 = high.
            case SEAT_COOLER -> new FleetCommands.FleetCommand("remote_seat_cooler_request",
                    Map.of("seat_position", command.seat() == TeslaSeat.FRONT_LEFT ? 1 : 2,
                            "seat_cooler_level", command.level() + 1));
            case STEERING_WHEEL_HEATER -> new FleetCommands.FleetCommand("remote_steering_wheel_heater_request",
                    Map.of("on", command.on()));
            case BIOWEAPON_MODE -> new FleetCommands.FleetCommand("set_bioweapon_mode",
                    Map.of("on", command.on(), "manual_override", false));
            case CLIMATE_KEEPER -> new FleetCommands.FleetCommand("set_climate_keeper_mode",
                    Map.of("climate_keeper_mode", keeperMode(command.mode()), "manual_override", false));
            case CABIN_OVERHEAT_PROTECTION -> new FleetCommands.FleetCommand("set_cabin_overheat_protection",
                    Map.of("on", !"OFF".equals(command.mode()), "fan_only", "FAN_ONLY".equals(command.mode())));
            // Car enum: 1 = low (30 °C), 2 = medium (35 °C), 3 = high (40 °C); 0 is "unspecified".
            case COP_TEMPERATURE -> new FleetCommands.FleetCommand("set_cop_temp",
                    Map.of("cop_temp", switch (command.mode()) {
                        case "LOW" -> 1;
                        case "MEDIUM" -> 2;
                        default -> 3;
                    }));
        };
    }

    /** Index into the proxy's seat list: front left/right, second row left, (left back), center, right. */
    private static int heaterPosition(TeslaSeat seat) {
        return switch (seat) {
            case FRONT_LEFT -> 0;
            case FRONT_RIGHT -> 1;
            case REAR_LEFT -> 2;
            case REAR_CENTER -> 4;
            case REAR_RIGHT -> 5;
        };
    }

    private static int keeperMode(String mode) {
        return switch (mode) {
            case "ON" -> 1;
            case "DOG" -> 2;
            case "CAMP" -> 3;
            default -> 0;
        };
    }
}
