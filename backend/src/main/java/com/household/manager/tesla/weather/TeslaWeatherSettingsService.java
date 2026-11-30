package com.household.manager.tesla.weather;

import com.household.manager.audit.AuditService;
import com.household.manager.service.ApplicationSettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Map;

/**
 * Settings of the weather at the car (Admin → Tesla), stored in {@code application_settings},
 * category {@code TESLA_WEATHER}. Reading never throws: it runs with every weather tick.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TeslaWeatherSettingsService {

    static final String CATEGORY = "TESLA_WEATHER";
    static final String KEY_ENABLED = "enabled";
    static final String KEY_FROST_THRESHOLD = "frost_threshold_c";

    /** Windows and wipers ice up a few degrees above 0 °C (clear nights cool surfaces below air temperature). */
    public static final double DEFAULT_FROST_THRESHOLD_C = 3.0;
    public static final double MIN_FROST_THRESHOLD_C = -5.0;
    public static final double MAX_FROST_THRESHOLD_C = 10.0;

    public record Values(boolean enabled, double frostThresholdC) {
    }

    private final ApplicationSettingsService applicationSettings;
    private final AuditService auditService;

    public Values current() {
        Map<String, String> values;
        try {
            values = applicationSettings.getSettingsByCategory(CATEGORY);
        } catch (Exception ex) {
            log.warn("Tesla weather settings not readable: {}", ex.getMessage());
            return defaults();
        }
        return new Values(parseEnabled(values.get(KEY_ENABLED)), parseThreshold(values.get(KEY_FROST_THRESHOLD)));
    }

    /** {@code null} keeps the stored value. */
    public Values update(Boolean enabled, Double frostThresholdC) {
        if (frostThresholdC != null && !isValid(frostThresholdC)) {
            throw new IllegalArgumentException(String.format(Locale.GERMANY,
                    "Die Frostschwelle muss zwischen %.0f und %.0f °C liegen.",
                    MIN_FROST_THRESHOLD_C, MAX_FROST_THRESHOLD_C));
        }
        Values before = current();
        boolean newEnabled = enabled != null ? enabled : before.enabled();
        double newThreshold = frostThresholdC != null ? Math.round(frostThresholdC * 10.0) / 10.0
                : before.frostThresholdC();
        applicationSettings.saveSettings(CATEGORY, Map.of(
                KEY_ENABLED, String.valueOf(newEnabled),
                KEY_FROST_THRESHOLD, String.valueOf(newThreshold)));
        auditService.record("tesla.weather.settings.update",
                "enabled=" + newEnabled + ", frostThresholdC=" + newThreshold);
        return current();
    }

    static Values defaults() {
        return new Values(true, DEFAULT_FROST_THRESHOLD_C);
    }

    private static boolean parseEnabled(String raw) {
        return raw == null || raw.isBlank() || !"false".equalsIgnoreCase(raw.trim());
    }

    private static double parseThreshold(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_FROST_THRESHOLD_C;
        }
        try {
            double value = Double.parseDouble(raw.trim());
            if (isValid(value)) {
                return value;
            }
        } catch (NumberFormatException ignored) {
            // falls back to the default
        }
        log.warn("Invalid Tesla frost threshold '{}', using {}", raw, DEFAULT_FROST_THRESHOLD_C);
        return DEFAULT_FROST_THRESHOLD_C;
    }

    private static boolean isValid(double value) {
        return Double.isFinite(value) && value >= MIN_FROST_THRESHOLD_C && value <= MAX_FROST_THRESHOLD_C;
    }
}
