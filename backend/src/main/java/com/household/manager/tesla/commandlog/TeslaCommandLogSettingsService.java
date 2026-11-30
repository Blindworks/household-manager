package com.household.manager.tesla.commandlog;

import com.household.manager.audit.AuditService;
import com.household.manager.service.ApplicationSettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * How long the Tesla command log is kept (Admin → Tesla), stored in {@code application_settings},
 * category {@code TESLA_COMMAND_LOG}. Reading never throws.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TeslaCommandLogSettingsService {

    static final String CATEGORY = "TESLA_COMMAND_LOG";
    static final String KEY_RETENTION_DAYS = "retention_days";

    public static final int DEFAULT_RETENTION_DAYS = 365;
    public static final int MIN_RETENTION_DAYS = 7;
    public static final int MAX_RETENTION_DAYS = 3650;

    private final ApplicationSettingsService applicationSettings;
    private final AuditService auditService;

    public int retentionDays() {
        String raw;
        try {
            raw = applicationSettings.getSettingsByCategory(CATEGORY).get(KEY_RETENTION_DAYS);
        } catch (Exception ex) {
            log.warn("Tesla command log settings not readable: {}", ex.getMessage());
            return DEFAULT_RETENTION_DAYS;
        }
        if (raw == null || raw.isBlank()) {
            return DEFAULT_RETENTION_DAYS;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (isValid(value)) {
                return value;
            }
        } catch (NumberFormatException ignored) {
            // falls back to the default
        }
        log.warn("Invalid Tesla command log retention '{}', using {}", raw, DEFAULT_RETENTION_DAYS);
        return DEFAULT_RETENTION_DAYS;
    }

    public int update(Integer retentionDays) {
        if (retentionDays == null || !isValid(retentionDays)) {
            throw new IllegalArgumentException("Die Aufbewahrung muss zwischen " + MIN_RETENTION_DAYS
                    + " und " + MAX_RETENTION_DAYS + " Tagen liegen.");
        }
        applicationSettings.saveSettings(CATEGORY, Map.of(KEY_RETENTION_DAYS, String.valueOf(retentionDays)));
        auditService.record("tesla.command-log.settings.update", "retentionDays=" + retentionDays);
        return retentionDays();
    }

    private static boolean isValid(int value) {
        return value >= MIN_RETENTION_DAYS && value <= MAX_RETENTION_DAYS;
    }
}
