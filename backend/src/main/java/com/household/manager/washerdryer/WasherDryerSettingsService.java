package com.household.manager.washerdryer;

import com.household.manager.audit.AuditService;
import com.household.manager.service.ApplicationSettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Washer/dryer thresholds in {@code application_settings}, category {@value #CATEGORY}.
 *
 * <p>Reading never throws: the detector reads every 30 s, a broken value falls back to its
 * default (a broken threshold set falls back to all defaults). {@link #update} validates the
 * whole set and saves it in one go.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class WasherDryerSettingsService {

    static final String CATEGORY = "WASHER_DRYER";
    static final String KEY_ENABLED = "enabled";
    static final String KEY_POWER_ENTITY = "power_entity_id";
    static final String KEY_START_WATTS = "start_watts";
    static final String KEY_DRYER_WATTS = "dryer_watts";
    static final String KEY_OFF_WATTS = "off_watts";
    static final String KEY_OFF_MINUTES = "off_minutes";
    static final String KEY_CLASSIFY_MINUTES = "classify_minutes";

    static final double MIN_START_WATTS = 1;
    static final double MAX_START_WATTS = 500;
    static final double MIN_DRYER_WATTS = 500;
    static final double MAX_DRYER_WATTS = 5000;
    static final double MIN_OFF_WATTS = 0.5;
    static final double MAX_OFF_WATTS = 100;
    static final int MIN_OFF_MINUTES = 1;
    static final int MAX_OFF_MINUTES = 120;
    static final int MIN_CLASSIFY_MINUTES = 1;
    static final int MAX_CLASSIFY_MINUTES = 30;
    static final int MAX_ENTITY_ID_LENGTH = 255;

    private final ApplicationSettingsService applicationSettings;
    private final AuditService auditService;

    public WasherDryerSettings current() {
        WasherDryerSettings defaults = WasherDryerSettings.defaults();
        Map<String, String> raw;
        try {
            raw = applicationSettings.getSettingsByCategory(CATEGORY);
        } catch (Exception ex) {
            log.warn("Washer/dryer settings could not be read, using defaults", ex);
            return defaults;
        }
        WasherDryerSettings read = new WasherDryerSettings(
                readBoolean(raw.get(KEY_ENABLED), defaults.enabled()),
                readEntityId(raw.get(KEY_POWER_ENTITY), defaults.powerEntityId()),
                readDouble(raw.get(KEY_START_WATTS), defaults.startWatts()),
                readDouble(raw.get(KEY_DRYER_WATTS), defaults.dryerWatts()),
                readDouble(raw.get(KEY_OFF_WATTS), defaults.offWatts()),
                readInt(raw.get(KEY_OFF_MINUTES), defaults.offMinutes()),
                readInt(raw.get(KEY_CLASSIFY_MINUTES), defaults.classifyMinutes()));
        try {
            validate(read);
            return read;
        } catch (IllegalArgumentException ex) {
            log.warn("Stored washer/dryer settings are inconsistent ({}), using default thresholds", ex.getMessage());
            return new WasherDryerSettings(read.enabled(), read.powerEntityId(), defaults.startWatts(),
                    defaults.dryerWatts(), defaults.offWatts(), defaults.offMinutes(), defaults.classifyMinutes());
        }
    }

    /** Validates and saves the whole set; invalid input throws {@link IllegalArgumentException} (400). */
    public WasherDryerSettings update(WasherDryerSettings settings) {
        if (settings == null) {
            throw new IllegalArgumentException("Die Einstellungen fehlen.");
        }
        WasherDryerSettings normalized = new WasherDryerSettings(settings.enabled(),
                settings.powerEntityId() == null ? null : settings.powerEntityId().trim(),
                settings.startWatts(), settings.dryerWatts(), settings.offWatts(),
                settings.offMinutes(), settings.classifyMinutes());
        validate(normalized);
        Map<String, String> values = new LinkedHashMap<>();
        values.put(KEY_ENABLED, Boolean.toString(normalized.enabled()));
        values.put(KEY_POWER_ENTITY, normalized.powerEntityId());
        values.put(KEY_START_WATTS, format(normalized.startWatts()));
        values.put(KEY_DRYER_WATTS, format(normalized.dryerWatts()));
        values.put(KEY_OFF_WATTS, format(normalized.offWatts()));
        values.put(KEY_OFF_MINUTES, Integer.toString(normalized.offMinutes()));
        values.put(KEY_CLASSIFY_MINUTES, Integer.toString(normalized.classifyMinutes()));
        applicationSettings.saveSettings(CATEGORY, values);
        auditService.record("washer-dryer.settings.update", values.toString());
        return normalized;
    }

    static void validate(WasherDryerSettings s) {
        String entityId = s.powerEntityId();
        if (entityId == null || entityId.isBlank() || !entityId.startsWith("sensor.")
                || entityId.length() > MAX_ENTITY_ID_LENGTH) {
            throw new IllegalArgumentException("Bitte einen Leistungssensor wählen.");
        }
        requireRange(s.startWatts(), MIN_START_WATTS, MAX_START_WATTS, "Startschwelle");
        requireRange(s.dryerWatts(), MIN_DRYER_WATTS, MAX_DRYER_WATTS, "Trockner-Schwelle");
        requireRange(s.offWatts(), MIN_OFF_WATTS, MAX_OFF_WATTS, "Aus-Schwelle");
        requireRange(s.offMinutes(), MIN_OFF_MINUTES, MAX_OFF_MINUTES, "Ruhezeit bis Aus");
        requireRange(s.classifyMinutes(), MIN_CLASSIFY_MINUTES, MAX_CLASSIFY_MINUTES, "Erkennungszeit");
        if (s.offWatts() >= s.startWatts()) {
            throw new IllegalArgumentException("Die Aus-Schwelle muss unter der Startschwelle liegen.");
        }
        if (s.startWatts() >= s.dryerWatts()) {
            throw new IllegalArgumentException("Die Startschwelle muss unter der Trockner-Schwelle liegen.");
        }
    }

    private static void requireRange(double value, double min, double max, String label) {
        if (!Double.isFinite(value) || value < min || value > max) {
            throw new IllegalArgumentException(label + " muss zwischen " + format(min) + " und "
                    + format(max) + " liegen.");
        }
    }

    private static String format(double value) {
        return value == Math.rint(value) ? Long.toString((long) value) : String.format(Locale.ROOT, "%s", value);
    }

    private static boolean readBoolean(String raw, boolean fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        return Boolean.parseBoolean(raw.trim());
    }

    private static String readEntityId(String raw, String fallback) {
        return raw == null || raw.isBlank() ? fallback : raw.trim();
    }

    private static double readDouble(String raw, double fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            double value = Double.parseDouble(raw.trim());
            return Double.isFinite(value) ? value : fallback;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static int readInt(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
