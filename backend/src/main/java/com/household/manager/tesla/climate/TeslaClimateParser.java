package com.household.manager.tesla.climate;

import tools.jackson.databind.JsonNode;

import java.util.Locale;

/**
 * Reads {@link TeslaClimateState} from a Tesla vehicle state ({@code vehicle_data} of the
 * Fleet API or Tessie's {@code /state}, both use the same field names). Only place that knows
 * the names of the climate fields.
 */
public final class TeslaClimateParser {

    private TeslaClimateParser() {
    }

    /** {@code null} when the state carries no {@code climate_state}. */
    public static TeslaClimateState parse(JsonNode state) {
        JsonNode climate = state.path("climate_state");
        if (!climate.isObject() || climate.isEmpty()) {
            return null;
        }
        JsonNode config = state.path("vehicle_config");
        Integer rearHeaters = integer(config, "rear_seat_heaters");
        return new TeslaClimateState(
                number(climate, "driver_temp_setting"),
                number(climate, "passenger_temp_setting"),
                number(climate, "min_avail_temp"),
                number(climate, "max_avail_temp"),
                integer(climate, "seat_heater_left"),
                integer(climate, "seat_heater_right"),
                integer(climate, "seat_heater_rear_left"),
                integer(climate, "seat_heater_rear_center"),
                integer(climate, "seat_heater_rear_right"),
                integer(climate, "seat_fan_front_left"),
                integer(climate, "seat_fan_front_right"),
                bool(climate, "steering_wheel_heater"),
                keeper(text(climate, "climate_keeper_mode")),
                overheat(text(climate, "cabin_overheat_protection")),
                copTemperature(text(climate, "cop_activation_temperature")),
                bool(climate, "bioweapon_mode"),
                rearHeaters == null ? null : rearHeaters > 0,
                bool(config, "has_seat_cooling"));
    }

    private static String keeper(String value) {
        if (value == null) {
            return null;
        }
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "off" -> "OFF";
            case "on", "keep" -> "ON";
            case "dog" -> "DOG";
            case "camp" -> "CAMP";
            default -> null;
        };
    }

    private static String overheat(String value) {
        if (value == null) {
            return null;
        }
        return switch (value.toLowerCase(Locale.ROOT).replace("_", "")) {
            case "off" -> "OFF";
            case "on" -> "ON";
            case "fanonly" -> "FAN_ONLY";
            default -> null;
        };
    }

    private static String copTemperature(String value) {
        if (value == null) {
            return null;
        }
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "low" -> "LOW";
            case "medium", "med" -> "MEDIUM";
            case "high" -> "HIGH";
            default -> null;
        };
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() || value.asString().isBlank() ? null : value.asString();
    }

    private static Double number(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (value.isNumber()) {
            return value.asDouble();
        }
        try {
            return Double.parseDouble(value.asString());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static Integer integer(JsonNode node, String field) {
        Double value = number(node, field);
        return value == null ? null : (int) Math.round(value);
    }

    private static Boolean bool(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (value.isBoolean()) {
            return value.asBoolean();
        }
        String text = value.asString();
        return "true".equalsIgnoreCase(text) || "false".equalsIgnoreCase(text) ? Boolean.parseBoolean(text) : null;
    }
}
