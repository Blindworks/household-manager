package com.household.manager.tesla.fuel;

import com.household.manager.audit.AuditService;
import com.household.manager.service.ApplicationSettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Comparison car of the Tesla costs (Admin → Tesla): its name, the Tankerkönig API key for the live E10 price
 * and the search radius around home. Stored in {@code application_settings}, category {@code TESLA_FUEL}.
 * Consumption and the manual fallback fuel price stay in the cost settings. The key is never returned.
 * Reading never throws.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FuelComparisonSettingsService {

    static final String CATEGORY = "TESLA_FUEL";
    static final String KEY_CAR_NAME = "car_name";
    static final String KEY_API_KEY = "tankerkoenig_api_key";
    static final String KEY_RADIUS = "radius_km";

    public static final String DEFAULT_CAR_NAME = "Mercedes A-Klasse";
    public static final int MAX_CAR_NAME_LENGTH = 60;
    public static final double MIN_RADIUS_KM = 1;
    /** Tankerkönig allows at most 25 km. */
    public static final double MAX_RADIUS_KM = 25;
    public static final double DEFAULT_RADIUS_KM = 5;

    private final ApplicationSettingsService applicationSettings;
    private final AuditService auditService;

    /** {@code apiKey} {@code null} = not set. */
    public record Values(String carName, String apiKey, double radiusKm) {

        public boolean apiKeyConfigured() {
            return apiKey != null;
        }
    }

    public Values current() {
        try {
            Map<String, String> values = applicationSettings.getSettingsByCategory(CATEGORY);
            String name = values.get(KEY_CAR_NAME);
            String key = values.get(KEY_API_KEY);
            return new Values(name == null || name.isBlank() ? DEFAULT_CAR_NAME : name.trim(),
                    key == null || key.isBlank() ? null : key.trim(), radius(values.get(KEY_RADIUS)));
        } catch (Exception ex) {
            log.warn("Fuel comparison settings not readable: {}", ex.getMessage());
            return new Values(DEFAULT_CAR_NAME, null, DEFAULT_RADIUS_KM);
        }
    }

    /**
     * Saves the settings. {@code carName} blank = default name; {@code apiKey} {@code null} = unchanged, blank =
     * removed; {@code radiusKm} {@code null} = default.
     */
    public Values update(String carName, String apiKey, Double radiusKm) {
        String name = carName == null ? "" : carName.trim();
        if (name.length() > MAX_CAR_NAME_LENGTH) {
            throw new IllegalArgumentException("Der Name darf höchstens " + MAX_CAR_NAME_LENGTH + " Zeichen haben.");
        }
        if (radiusKm != null && !(Double.isFinite(radiusKm) && radiusKm >= MIN_RADIUS_KM && radiusKm <= MAX_RADIUS_KM)) {
            throw new IllegalArgumentException(String.format(Locale.GERMANY,
                    "Der Umkreis muss zwischen %.0f und %.0f km liegen.", MIN_RADIUS_KM, MAX_RADIUS_KM));
        }
        String key = apiKey == null ? null : apiKey.trim();
        if (key != null && !key.isEmpty() && !key.matches("[0-9a-fA-F-]{36}")) {
            throw new IllegalArgumentException("Der Tankerkönig-Schlüssel hat das Format 00000000-0000-0000-0000-000000000000.");
        }
        Map<String, String> values = new HashMap<>();
        values.put(KEY_CAR_NAME, name);
        values.put(KEY_RADIUS, radiusKm == null ? "" : String.valueOf(Math.round(radiusKm * 10) / 10.0));
        if (key != null) {
            values.put(KEY_API_KEY, key);
        }
        applicationSettings.saveSettings(CATEGORY, values);
        Values saved = current();
        auditService.record("tesla.fuel.settings.update", "car=" + saved.carName() + " radius=" + saved.radiusKm()
                + " key=" + (key == null ? "unchanged" : key.isEmpty() ? "removed" : "set"));
        return saved;
    }

    private static double radius(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_RADIUS_KM;
        }
        try {
            double value = Double.parseDouble(raw.trim());
            if (Double.isFinite(value) && value >= MIN_RADIUS_KM && value <= MAX_RADIUS_KM) {
                return value;
            }
        } catch (NumberFormatException ignored) {
            // falls back to the default
        }
        log.warn("Invalid fuel search radius '{}', using the default", raw);
        return DEFAULT_RADIUS_KM;
    }
}
