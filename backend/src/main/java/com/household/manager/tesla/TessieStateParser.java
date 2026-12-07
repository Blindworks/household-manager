package com.household.manager.tesla;

import tools.jackson.databind.JsonNode;
import com.household.manager.tesla.tires.TeslaTirePressure;
import com.household.manager.tesla.climate.TeslaClimateParser;

import java.time.Instant;

/**
 * Liest den Tessie-Zustand ({@code GET /{vin}/state}, auch {@code last_state} der
 * Fahrzeugliste) in einen {@link TeslaVehicleSnapshot}. Einzige Stelle, die Feldnamen
 * und Einheiten der Tesla-Antwort kennt.
 *
 * <p>Tesla liefert Reichweiten immer in Meilen, unabhängig von der Anzeigeeinheit im
 * Auto; Temperaturen in °C. Fehlende Felder bleiben {@code null}.
 */
public final class TessieStateParser {

    static final double KM_PER_MILE = 1.609344;

    private TessieStateParser() {
    }

    public static TeslaVehicleSnapshot parse(JsonNode state, String fallbackVin) {
        JsonNode charge = state.path("charge_state");
        JsonNode climate = state.path("climate_state");
        JsonNode vehicle = state.path("vehicle_state");
        JsonNode drive = state.path("drive_state");
        JsonNode config = state.path("vehicle_config");

        String vin = text(state, "vin");
        Double rangeMiles = number(charge, "battery_range");
        String chargingState = text(charge, "charging_state");
        Boolean scheduledPending = bool(charge, "scheduled_charging_pending");
        Long scheduledStart = longValue(charge, "scheduled_charging_start_time");

        return new TeslaVehicleSnapshot(
                vin != null ? vin : fallbackVin,
                text(state, "display_name"),
                text(state, "state"),
                integer(charge, "battery_level"),
                rangeMiles == null ? null : round1(rangeMiles * KM_PER_MILE),
                integer(charge, "charge_limit_soc"),
                chargingState,
                chargingState == null ? null : !"Disconnected".equalsIgnoreCase(chargingState),
                number(charge, "charger_power"),
                integer(charge, "minutes_to_full_charge"),
                scheduledPending,
                Boolean.TRUE.equals(scheduledPending) && scheduledStart != null && scheduledStart > 0
                        ? Instant.ofEpochSecond(scheduledStart) : null,
                bool(charge, "charge_port_door_open"),
                bool(vehicle, "locked"),
                bool(vehicle, "sentry_mode"),
                bool(climate, "is_climate_on"),
                defrost(climate),
                number(climate, "inside_temp"),
                number(climate, "outside_temp"),
                number(drive, "latitude"),
                number(drive, "longitude"),
                text(drive, "shift_state"),
                text(config, "car_type"),
                text(config, "exterior_color"),
                text(config, "wheel_type"),
                text(state, "option_codes"),
                timestamp(charge),
                chargeDetails(charge),
                TeslaTirePressure.parse(vehicle),
                heading(drive),
                epochSeconds(drive, "gps_as_of"),
                openings(vehicle),
                TeslaClimateParser.parse(state),
                km(number(vehicle, "odometer")),
                km(number(drive, "speed")),
                softwareVersion(text(vehicle, "car_version")),
                updateStatus(vehicle) == null ? null : blankToNull(text(vehicle.path("software_update"), "version")),
                updateStatus(vehicle));
    }

    /** {@code "2026.38.4 0ff57cb2f1c8"} → {@code "2026.38.4"}; blank stays {@code null}. */
    static String softwareVersion(String carVersion) {
        String value = blankToNull(carVersion);
        return value == null ? null : value.split("\\s+")[0];
    }

    /** Status of a pending update; Tesla sends an empty string when there is none. */
    private static String updateStatus(JsonNode vehicle) {
        return blankToNull(text(vehicle.path("software_update"), "status"));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** Miles to km with one decimal; {@code null} stays {@code null}. */
    private static Double km(Double miles) {
        return miles == null ? null : round1(miles * KM_PER_MILE);
    }

    private static Integer heading(JsonNode drive) {
        Integer value = integer(drive, "heading");
        return value == null || value < 0 || value > 360 ? null : value % 360;
    }

    private static Instant epochSeconds(JsonNode node, String field) {
        Long value = longValue(node, field);
        return value == null || value <= 0 ? null : Instant.ofEpochSecond(value);
    }

    private static TeslaChargeDetails chargeDetails(JsonNode charge) {
        if (charge.isMissingNode() || charge.isNull()) {
            return null;
        }
        Double rangeAddedMiles = number(charge, "charge_miles_added_rated");
        return TeslaChargeDetails.builder()
                .chargeCurrentRequest(integer(charge, "charge_current_request"))
                .chargeCurrentRequestMax(integer(charge, "charge_current_request_max"))
                .chargerVoltage(integer(charge, "charger_voltage"))
                .chargerActualCurrent(integer(charge, "charger_actual_current"))
                .chargerPhases(integer(charge, "charger_phases"))
                .energyAddedKwh(number(charge, "charge_energy_added"))
                .rangeAddedKm(rangeAddedMiles == null ? null : round1(rangeAddedMiles * KM_PER_MILE))
                .fastChargerPresent(bool(charge, "fast_charger_present"))
                .chargeLimitMin(integer(charge, "charge_limit_soc_min"))
                .chargeLimitMax(integer(charge, "charge_limit_soc_max"))
                .scheduledChargingMode(text(charge, "scheduled_charging_mode"))
                .scheduledChargingMinutes(integer(charge, "scheduled_charging_start_time_app"))
                .build();
    }

    /**
     * Doors ({@code df}, {@code dr}, {@code pf}, {@code pr}), frunk ({@code ft}), trunk ({@code rt}) and
     * windows ({@code fd_window} …): 0 = closed, anything else = open (windows: vented or open).
     */
    static TeslaOpenings openings(JsonNode vehicle) {
        TeslaOpenings openings = TeslaOpenings.builder()
                .driverFrontDoor(open(vehicle, "df"))
                .driverRearDoor(open(vehicle, "dr"))
                .passengerFrontDoor(open(vehicle, "pf"))
                .passengerRearDoor(open(vehicle, "pr"))
                .frunk(open(vehicle, "ft"))
                .trunk(open(vehicle, "rt"))
                .driverFrontWindow(open(vehicle, "fd_window"))
                .driverRearWindow(open(vehicle, "rd_window"))
                .passengerFrontWindow(open(vehicle, "fp_window"))
                .passengerRearWindow(open(vehicle, "rp_window"))
                .build();
        return openings.isEmpty() ? null : openings;
    }

    private static Boolean open(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value != null && value.isBoolean()) {
            return value.asBoolean();
        }
        Double number = number(node, field);
        return number == null ? null : number != 0;
    }

    /** Enteisen gilt als an, wenn der Max-Defrost-Modus läuft oder die Frontscheibenheizung an ist. */
    private static Boolean defrost(JsonNode climate) {
        Integer mode = integer(climate, "defrost_mode");
        Boolean front = bool(climate, "is_front_defroster_on");
        if (mode == null && front == null) {
            return null;
        }
        return (mode != null && mode > 0) || Boolean.TRUE.equals(front);
    }

    private static Instant timestamp(JsonNode charge) {
        Long value = longValue(charge, "timestamp");
        if (value == null || value <= 0) {
            return null;
        }
        // Tesla liefert Millisekunden; ein Wert in Sekunden wäre vor 1971.
        return value > 100_000_000_000L ? Instant.ofEpochMilli(value) : Instant.ofEpochSecond(value);
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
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

    private static Long longValue(JsonNode node, String field) {
        Double value = number(node, field);
        return value == null ? null : value.longValue();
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
        if ("true".equalsIgnoreCase(text) || "false".equalsIgnoreCase(text)) {
            return Boolean.parseBoolean(text);
        }
        return null;
    }
}
