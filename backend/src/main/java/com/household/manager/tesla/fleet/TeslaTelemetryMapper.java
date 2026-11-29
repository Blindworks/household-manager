package com.household.manager.tesla.fleet;

import com.fasterxml.jackson.databind.JsonNode;
import com.household.manager.tesla.TeslaVehicleSnapshot;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;

/**
 * Only place that knows Fleet Telemetry field names: applies one batch of signals to a snapshot.
 * Missing or invalid values ({@code null}) leave the field untouched, nothing is guessed.
 * Units are converted to household units like {@code TessieStateParser} does (miles → km, hours → minutes).
 */
public final class TeslaTelemetryMapper {

    static final double KM_PER_MILE = 1.609344;

    /** Connectivity pseudo field, set from {@code <base>/<vin>/connectivity}. */
    public static final String CONNECTIVITY = "_connectivity";

    private TeslaTelemetryMapper() {
    }

    /**
     * @param batch  signals received since the last flush
     * @param latest every signal seen since startup (needed where two signals form one value, e.g. AC/DC power)
     */
    public static TeslaVehicleSnapshot apply(TeslaVehicleSnapshot base, Map<String, JsonNode> batch,
                                             Map<String, JsonNode> latest, Instant now) {
        TeslaVehicleSnapshot.TeslaVehicleSnapshotBuilder b = base.toBuilder();
        boolean measured = false;

        Integer battery = intValue(batch.get("BatteryLevel"));
        if (battery != null) {
            b.batteryLevel(battery);
            measured = true;
        }
        Double range = number(batch.get("RatedRange"));
        if (range != null) {
            b.rangeKm(Math.round(range * KM_PER_MILE * 10) / 10.0);
            measured = true;
        }
        Integer limit = intValue(batch.get("ChargeLimitSoc"));
        if (limit != null) {
            b.chargeLimit(limit);
        }
        String charge = enumValue(batch.get("DetailedChargeState"), "DetailedChargeState");
        if (charge != null && !"Unknown".equalsIgnoreCase(charge)) {
            b.chargingState(charge);
            b.pluggedIn(!"Disconnected".equalsIgnoreCase(charge));
            measured = true;
        }
        if (batch.containsKey("ACChargingPower") || batch.containsKey("DCChargingPower")) {
            Double ac = number(latest.get("ACChargingPower"));
            Double dc = number(latest.get("DCChargingPower"));
            if (ac != null || dc != null) {
                double power = Math.max(ac == null ? 0 : ac, dc == null ? 0 : dc);
                b.chargerPowerKw(Math.round(power * 10) / 10.0);
            }
        }
        Double hoursToFull = number(batch.get("TimeToFullCharge"));
        if (hoursToFull != null) {
            b.minutesToFullCharge((int) Math.round(hoursToFull * 60));
        }
        Boolean pending = bool(batch.get("ScheduledChargingPending"));
        if (pending != null) {
            b.scheduledChargingPending(pending);
            if (!pending) {
                b.scheduledChargeAt(null);
            }
        }
        Double start = number(batch.get("ScheduledChargingStartTime"));
        if (start != null && start > 0) {
            long epochMillis = start > 1e12 ? start.longValue() : (long) (start * 1000);
            b.scheduledChargeAt(Instant.ofEpochMilli(epochMillis));
        }
        Boolean portOpen = bool(batch.get("ChargePortDoorOpen"));
        if (portOpen != null) {
            b.chargePortOpen(portOpen);
        }
        Boolean locked = bool(batch.get("Locked"));
        if (locked != null) {
            b.locked(locked);
        }
        String hvac = enumValue(batch.get("HvacPower"), "HvacPowerState");
        if (hvac != null && !"Unknown".equalsIgnoreCase(hvac)) {
            b.climateOn(!"Off".equalsIgnoreCase(hvac));
        }
        String defrost = enumValue(batch.get("DefrostMode"), "DefrostModeState");
        if (defrost != null && !"Unknown".equalsIgnoreCase(defrost)) {
            b.defrostOn(!"Off".equalsIgnoreCase(defrost));
        }
        Double inside = number(batch.get("InsideTemp"));
        if (inside != null) {
            b.insideTemp(inside);
        }
        Double outside = number(batch.get("OutsideTemp"));
        if (outside != null) {
            b.outsideTemp(outside);
        }
        JsonNode location = batch.get("Location");
        if (location != null && location.isObject()) {
            Double lat = number(location.get("latitude"));
            Double lon = number(location.get("longitude"));
            if (lat != null && lon != null) {
                b.latitude(lat);
                b.longitude(lon);
            }
        }
        String gear = enumValue(batch.get("Gear"), "ShiftState");
        if (gear != null) {
            b.shiftState("Invalid".equalsIgnoreCase(gear) || "SNA".equalsIgnoreCase(gear)
                    || "Unknown".equalsIgnoreCase(gear) ? null : gear);
        }
        String name = text(batch.get("VehicleName"));
        if (name != null) {
            b.displayName(name);
        }
        JsonNode connectivity = batch.get(CONNECTIVITY);
        if (connectivity != null) {
            String status = text(connectivity.isObject() ? connectivity.get("Status") : connectivity);
            if ("CONNECTED".equalsIgnoreCase(status)) {
                b.vehicleState("online");
            } else if ("DISCONNECTED".equalsIgnoreCase(status)) {
                b.vehicleState("offline");
            }
        } else if (!batch.isEmpty()) {
            // a car that streams signals is awake
            b.vehicleState("online");
        }
        if (measured) {
            b.measuredAt(now);
        }
        return b.build();
    }

    private static Double number(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isNumber()) {
            double value = node.asDouble();
            return Double.isFinite(value) ? value : null;
        }
        if (node.isTextual()) {
            try {
                double value = Double.parseDouble(node.asText().trim());
                return Double.isFinite(value) ? value : null;
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return null;
    }

    private static Integer intValue(JsonNode node) {
        Double value = number(node);
        return value == null ? null : (int) Math.round(value);
    }

    private static Boolean bool(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isBoolean()) {
            return node.asBoolean();
        }
        String text = node.asText().trim().toLowerCase(Locale.ROOT);
        return switch (text) {
            case "true" -> Boolean.TRUE;
            case "false" -> Boolean.FALSE;
            default -> null;
        };
    }

    private static String text(JsonNode node) {
        if (node == null || node.isNull() || node.isContainerNode()) {
            return null;
        }
        String text = node.asText().trim();
        return text.isEmpty() ? null : text;
    }

    /** Enum strings may come with their type name as prefix ({@code DetailedChargeStateCharging}). */
    private static String enumValue(JsonNode node, String prefix) {
        String text = text(node);
        if (text == null) {
            return null;
        }
        if (text.startsWith(prefix) && text.length() > prefix.length()) {
            text = text.substring(prefix.length());
        }
        return text;
    }
}
