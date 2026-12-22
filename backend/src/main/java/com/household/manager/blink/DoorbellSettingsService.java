package com.household.manager.blink;

import com.household.manager.audit.AuditService;
import com.household.manager.service.ApplicationSettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Doorbell dialog options in {@code application_settings}, category {@value #CATEGORY}.
 *
 * <p>Reading never throws: a broken setting must not swallow a ring.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DoorbellSettingsService {

    static final String CATEGORY = "DOORBELL";
    static final String KEY_ENABLED = "enabled";
    static final String KEY_DISPLAY_SECONDS = "display_seconds";
    static final int MIN_DISPLAY_SECONDS = 15;
    static final int MAX_DISPLAY_SECONDS = 300;

    private final ApplicationSettingsService applicationSettings;
    private final AuditService auditService;

    public DoorbellSettings current() {
        DoorbellSettings defaults = DoorbellSettings.defaults();
        try {
            Map<String, String> raw = applicationSettings.getSettingsByCategory(CATEGORY);
            return new DoorbellSettings(
                    readEnabled(raw.get(KEY_ENABLED), defaults.enabled()),
                    readSeconds(raw.get(KEY_DISPLAY_SECONDS), defaults.displaySeconds()));
        } catch (Exception ex) {
            log.warn("Doorbell settings could not be read, using defaults", ex);
            return defaults;
        }
    }

    /** Invalid input throws {@link IllegalArgumentException} (400). */
    public DoorbellSettings update(DoorbellSettings settings) {
        if (settings == null || !isValid(settings.displaySeconds())) {
            throw new IllegalArgumentException("Die Anzeigedauer muss zwischen " + MIN_DISPLAY_SECONDS
                    + " und " + MAX_DISPLAY_SECONDS + " Sekunden liegen.");
        }
        Map<String, String> values = new LinkedHashMap<>();
        values.put(KEY_ENABLED, Boolean.toString(settings.enabled()));
        values.put(KEY_DISPLAY_SECONDS, Integer.toString(settings.displaySeconds()));
        applicationSettings.saveSettings(CATEGORY, values);
        auditService.record("doorbell.settings.update", values.toString());
        return settings;
    }

    private static boolean isValid(int seconds) {
        return seconds >= MIN_DISPLAY_SECONDS && seconds <= MAX_DISPLAY_SECONDS;
    }

    private static boolean readEnabled(String raw, boolean fallback) {
        return raw == null || raw.isBlank() ? fallback : Boolean.parseBoolean(raw.trim());
    }

    private static int readSeconds(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            int seconds = Integer.parseInt(raw.trim());
            return isValid(seconds) ? seconds : fallback;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
