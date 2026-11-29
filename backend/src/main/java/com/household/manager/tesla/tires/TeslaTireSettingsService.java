package com.household.manager.tesla.tires;

import com.household.manager.audit.AuditService;
import com.household.manager.service.ApplicationSettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Map;

/**
 * Warning threshold for low tire pressure (Admin → Tesla), stored in {@code application_settings},
 * category {@code TESLA_TIRES}. Reading never throws: it runs with every poll.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TeslaTireSettingsService {

    static final String CATEGORY = "TESLA_TIRES";
    static final String KEY_LOW_PRESSURE = "low_pressure_bar";

    /** Below this a tire counts as low; Model 3/Y recommend about 2.9 bar cold. */
    public static final double DEFAULT_LOW_PRESSURE_BAR = 2.6;
    public static final double MIN_LOW_PRESSURE_BAR = 1.5;
    public static final double MAX_LOW_PRESSURE_BAR = 4.0;

    private final ApplicationSettingsService applicationSettings;
    private final AuditService auditService;

    public double lowPressureBar() {
        String raw;
        try {
            Map<String, String> values = applicationSettings.getSettingsByCategory(CATEGORY);
            raw = values.get(KEY_LOW_PRESSURE);
        } catch (Exception ex) {
            log.warn("Tesla tire settings not readable: {}", ex.getMessage());
            return DEFAULT_LOW_PRESSURE_BAR;
        }
        if (raw == null || raw.isBlank()) {
            return DEFAULT_LOW_PRESSURE_BAR;
        }
        try {
            double value = Double.parseDouble(raw.trim());
            if (isValid(value)) {
                return value;
            }
        } catch (NumberFormatException ignored) {
            // falls back to the default
        }
        log.warn("Invalid Tesla tire warning threshold '{}', using {}", raw, DEFAULT_LOW_PRESSURE_BAR);
        return DEFAULT_LOW_PRESSURE_BAR;
    }

    public double update(Double lowPressureBar) {
        if (lowPressureBar == null || !isValid(lowPressureBar)) {
            throw new IllegalArgumentException(String.format(Locale.GERMANY,
                    "Die Warnschwelle muss zwischen %.1f und %.1f bar liegen.",
                    MIN_LOW_PRESSURE_BAR, MAX_LOW_PRESSURE_BAR));
        }
        double rounded = Math.round(lowPressureBar * 100.0) / 100.0;
        applicationSettings.saveSettings(CATEGORY, Map.of(KEY_LOW_PRESSURE, String.valueOf(rounded)));
        auditService.record("tesla.tires.settings.update", "lowPressureBar=" + rounded);
        return lowPressureBar();
    }

    private static boolean isValid(double value) {
        return Double.isFinite(value) && value >= MIN_LOW_PRESSURE_BAR && value <= MAX_LOW_PRESSURE_BAR;
    }
}
