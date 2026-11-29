package com.household.manager.tesla.tires;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;

/**
 * Tire pressures of one car in bar, read from {@code vehicle_state} of Tesla's
 * {@code vehicle_data} (Fleet API and Tessie {@code /state} share the format). This is the
 * only place that knows the {@code tpms_*} field names.
 *
 * <p>Tesla reports bar regardless of the display unit in the car. Values stay {@code null}
 * when missing (the car only measures while driving or shortly after waking up).
 * Field names follow Tesla's documentation and were never checked against a real response.
 *
 * @param recommendedFront recommended cold pressure front ({@code tpms_rcp_front_value})
 * @param teslaWarnings    positions with Tesla's own soft or hard TPMS warning
 * @param measuredAt       newest {@code tpms_last_seen_pressure_time_*}, {@code null} if unknown
 */
public record TeslaTirePressure(
        Double frontLeft,
        Double frontRight,
        Double rearLeft,
        Double rearRight,
        Double recommendedFront,
        Double recommendedRear,
        Set<TirePosition> teslaWarnings,
        Instant measuredAt
) {

    public TeslaTirePressure {
        teslaWarnings = teslaWarnings == null || teslaWarnings.isEmpty()
                ? Set.of() : Set.copyOf(EnumSet.copyOf(teslaWarnings));
    }

    public Double pressure(TirePosition position) {
        return switch (position) {
            case FL -> frontLeft;
            case FR -> frontRight;
            case RL -> rearLeft;
            case RR -> rearRight;
        };
    }

    public Double recommended(TirePosition position) {
        return position.isFront() ? recommendedFront : recommendedRear;
    }

    /** {@code null} when the response carries no pressure at all. */
    public static TeslaTirePressure parse(JsonNode vehicleState) {
        if (vehicleState == null || vehicleState.isMissingNode() || vehicleState.isNull()) {
            return null;
        }
        Double fl = bar(vehicleState, "tpms_pressure_fl");
        Double fr = bar(vehicleState, "tpms_pressure_fr");
        Double rl = bar(vehicleState, "tpms_pressure_rl");
        Double rr = bar(vehicleState, "tpms_pressure_rr");
        if (fl == null && fr == null && rl == null && rr == null) {
            return null;
        }
        Set<TirePosition> warnings = EnumSet.noneOf(TirePosition.class);
        Instant measuredAt = null;
        for (TirePosition position : TirePosition.values()) {
            if (isTrue(vehicleState, "tpms_soft_warning_" + position.code())
                    || isTrue(vehicleState, "tpms_hard_warning_" + position.code())) {
                warnings.add(position);
            }
            Instant seen = epochSeconds(vehicleState, "tpms_last_seen_pressure_time_" + position.code());
            if (seen != null && (measuredAt == null || seen.isAfter(measuredAt))) {
                measuredAt = seen;
            }
        }
        return new TeslaTirePressure(fl, fr, rl, rr,
                bar(vehicleState, "tpms_rcp_front_value"), bar(vehicleState, "tpms_rcp_rear_value"),
                warnings, measuredAt);
    }

    /** Two decimals; a positive, plausible value (0 means "no reading" in Tesla's answers). */
    private static Double bar(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        double raw;
        if (value.isNumber()) {
            raw = value.asDouble();
        } else {
            try {
                raw = Double.parseDouble(value.asText());
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        if (!Double.isFinite(raw) || raw <= 0 || raw > 10) {
            return null;
        }
        return Math.round(raw * 100.0) / 100.0;
    }

    private static boolean isTrue(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value != null && (value.isBoolean() ? value.asBoolean() : "true".equalsIgnoreCase(value.asText()));
    }

    private static Instant epochSeconds(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || !value.canConvertToLong()) {
            return null;
        }
        long raw = value.asLong();
        if (raw <= 0) {
            return null;
        }
        return raw > 100_000_000_000L ? Instant.ofEpochMilli(raw) : Instant.ofEpochSecond(raw);
    }
}
