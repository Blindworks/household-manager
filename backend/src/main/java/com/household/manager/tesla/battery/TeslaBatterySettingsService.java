package com.household.manager.tesla.battery;

import com.household.manager.audit.AuditService;
import com.household.manager.service.ApplicationSettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Original battery values of the car as new (Admin → Tesla), stored in {@code application_settings},
 * category {@code TESLA_BATTERY}. Both are optional; without them health cannot be computed.
 * Reading never throws, an invalid stored value counts as unset.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TeslaBatterySettingsService {

    static final String CATEGORY = "TESLA_BATTERY";
    static final String KEY_CAPACITY = "original_capacity_kwh";
    static final String KEY_MAX_RANGE = "original_max_range_km";

    public static final double MIN_CAPACITY_KWH = 20;
    public static final double MAX_CAPACITY_KWH = 200;
    public static final double MIN_MAX_RANGE_KM = 100;
    public static final double MAX_MAX_RANGE_KM = 1000;

    private final ApplicationSettingsService applicationSettings;
    private final AuditService auditService;

    public record Values(Double originalCapacityKwh, Double originalMaxRangeKm) {
    }

    public Values current() {
        Map<String, String> values;
        try {
            values = applicationSettings.getSettingsByCategory(CATEGORY);
        } catch (Exception ex) {
            log.warn("Tesla battery settings not readable: {}", ex.getMessage());
            return new Values(null, null);
        }
        return new Values(parse(values.get(KEY_CAPACITY), MIN_CAPACITY_KWH, MAX_CAPACITY_KWH),
                parse(values.get(KEY_MAX_RANGE), MIN_MAX_RANGE_KM, MAX_MAX_RANGE_KM));
    }

    /** Saves both values; {@code null} clears one. */
    public Values update(Double capacityKwh, Double maxRangeKm) {
        check(capacityKwh, MIN_CAPACITY_KWH, MAX_CAPACITY_KWH, "Die Kapazität muss zwischen %.0f und %.0f kWh liegen.");
        check(maxRangeKm, MIN_MAX_RANGE_KM, MAX_MAX_RANGE_KM, "Die Reichweite muss zwischen %.0f und %.0f km liegen.");
        Map<String, String> values = new HashMap<>();
        values.put(KEY_CAPACITY, capacityKwh == null ? "" : String.valueOf(Math.round(capacityKwh * 10) / 10.0));
        values.put(KEY_MAX_RANGE, maxRangeKm == null ? "" : String.valueOf(Math.round(maxRangeKm * 10) / 10.0));
        applicationSettings.saveSettings(CATEGORY, values);
        auditService.record("tesla.battery.settings.update",
                "capacityKwh=" + (capacityKwh == null ? "-" : values.get(KEY_CAPACITY))
                        + " maxRangeKm=" + (maxRangeKm == null ? "-" : values.get(KEY_MAX_RANGE)));
        return current();
    }

    private static void check(Double value, double min, double max, String message) {
        if (value != null && !(Double.isFinite(value) && value >= min && value <= max)) {
            throw new IllegalArgumentException(String.format(Locale.GERMANY, message, min, max));
        }
    }

    private static Double parse(String raw, double min, double max) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            double value = Double.parseDouble(raw.trim());
            if (Double.isFinite(value) && value >= min && value <= max) {
                return value;
            }
        } catch (NumberFormatException ignored) {
            // counts as unset
        }
        log.warn("Invalid Tesla battery setting '{}', ignored", raw);
        return null;
    }
}
