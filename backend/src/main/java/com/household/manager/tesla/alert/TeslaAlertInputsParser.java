package com.household.manager.tesla.alert;

import com.fasterxml.jackson.databind.JsonNode;
import com.household.manager.tesla.TeslaVehicleSnapshot;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds {@link TeslaAlertInputs} from the snapshot plus the raw {@code vehicle_data} for fields
 * the snapshot does not carry. The only place that knows those extra Tesla field names.
 * Distances come in miles and are converted to km; tire pressures already come in bar.
 */
public final class TeslaAlertInputsParser {

    static final double KM_PER_MILE = 1.609344;

    /** Tesla field → German name; doors and trunks report 0 = closed, windows 0 = closed. */
    private static final Map<String, String> OPENINGS = new LinkedHashMap<>();

    static {
        OPENINGS.put("df", "Fahrertür");
        OPENINGS.put("pf", "Beifahrertür");
        OPENINGS.put("dr", "Tür hinten links");
        OPENINGS.put("pr", "Tür hinten rechts");
        OPENINGS.put("fd_window", "Fenster vorne links");
        OPENINGS.put("fp_window", "Fenster vorne rechts");
        OPENINGS.put("rd_window", "Fenster hinten links");
        OPENINGS.put("rp_window", "Fenster hinten rechts");
        OPENINGS.put("ft", "Frunk");
        OPENINGS.put("rt", "Kofferraum");
    }

    private TeslaAlertInputsParser() {
    }

    /** {@code raw} may be {@code null} (e.g. Tessie as source); then the extra fields stay unknown. */
    public static TeslaAlertInputs parse(TeslaVehicleSnapshot vehicle, JsonNode raw, Boolean atHome, Boolean raining) {
        JsonNode vehicleState = raw == null ? null : raw.path("vehicle_state");
        JsonNode drive = raw == null ? null : raw.path("drive_state");
        JsonNode climate = raw == null ? null : raw.path("climate_state");
        JsonNode update = vehicleState == null ? null : vehicleState.path("software_update");
        Double speedMph = number(drive, "speed");
        Double odometerMiles = number(vehicleState, "odometer");
        String status = text(update, "status");
        return TeslaAlertInputs.builder()
                .vin(vehicle.vin())
                .name(vehicle.displayName())
                .atHome(atHome)
                .raining(raining)
                .locked(vehicle.locked())
                .shiftState(vehicle.shiftState())
                .speedKmh(speedMph == null ? null : Math.round(speedMph * KM_PER_MILE * 10) / 10.0)
                .odometerKm(odometerMiles == null ? null : Math.round(odometerMiles * KM_PER_MILE * 10) / 10.0)
                .batteryLevel(vehicle.batteryLevel())
                .chargingState(vehicle.chargingState())
                .pluggedIn(vehicle.pluggedIn())
                .insideTemp(vehicle.insideTemp())
                .climateOn(vehicle.climateOn())
                .climateKeeperMode(text(climate, "climate_keeper_mode"))
                .openings(openings(vehicleState))
                .softwareUpdateStatus(status == null || status.isBlank() ? null : status)
                .softwareUpdateVersion(text(update, "version"))
                .tirePressureBar(Arrays.asList(number(vehicleState, "tpms_pressure_fl"),
                        number(vehicleState, "tpms_pressure_fr"), number(vehicleState, "tpms_pressure_rl"),
                        number(vehicleState, "tpms_pressure_rr")))
                .build();
    }

    private static List<String> openings(JsonNode vehicleState) {
        if (vehicleState == null) {
            return null;
        }
        List<String> open = new ArrayList<>();
        boolean known = false;
        for (Map.Entry<String, String> entry : OPENINGS.entrySet()) {
            JsonNode value = vehicleState.get(entry.getKey());
            if (value == null || !value.isNumber()) {
                continue;
            }
            known = true;
            if (value.asInt() != 0) {
                open.add(entry.getValue());
            }
        }
        return known ? open : null;
    }

    private static Double number(JsonNode node, String field) {
        if (node == null) {
            return null;
        }
        JsonNode value = node.get(field);
        return value != null && value.isNumber() ? value.asDouble() : null;
    }

    private static String text(JsonNode node, String field) {
        if (node == null) {
            return null;
        }
        JsonNode value = node.get(field);
        return value != null && value.isTextual() ? value.asText() : null;
    }
}
