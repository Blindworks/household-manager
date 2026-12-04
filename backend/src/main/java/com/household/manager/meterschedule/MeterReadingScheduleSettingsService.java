package com.household.manager.meterschedule;

import com.household.manager.audit.AuditService;
import com.household.manager.service.ApplicationSettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Weekly meter reading routine in {@code application_settings}, category {@value #CATEGORY}.
 *
 * <p>Reading never throws: a broken value falls back to its default. {@link #update} validates
 * the whole set and saves it in one go.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MeterReadingScheduleSettingsService {

    static final String CATEGORY = "METER_READING_SCHEDULE";
    static final String KEY_DAY = "day_of_week";
    static final String KEY_TIME = "time";
    static final String KEY_AUTO_ELECTRICITY = "auto_electricity";
    static final String KEY_ELECTRICITY_ENTITY = "electricity_entity_id";
    static final String KEY_REMIND_GAS = "remind_gas";
    static final String KEY_REMIND_WATER = "remind_water";
    static final int MAX_ENTITY_ID_LENGTH = 255;

    static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private final ApplicationSettingsService applicationSettings;
    private final AuditService auditService;

    public MeterReadingScheduleSettings current() {
        MeterReadingScheduleSettings defaults = MeterReadingScheduleSettings.defaults();
        Map<String, String> raw;
        try {
            raw = applicationSettings.getSettingsByCategory(CATEGORY);
        } catch (Exception ex) {
            log.warn("Meter reading schedule settings could not be read, using defaults", ex);
            return defaults;
        }
        return new MeterReadingScheduleSettings(
                readDay(raw.get(KEY_DAY), defaults.dayOfWeek()),
                readTime(raw.get(KEY_TIME), defaults.time()),
                readBoolean(raw.get(KEY_AUTO_ELECTRICITY), defaults.autoElectricity()),
                readEntityId(raw.get(KEY_ELECTRICITY_ENTITY), defaults.electricityEntityId()),
                readBoolean(raw.get(KEY_REMIND_GAS), defaults.remindGas()),
                readBoolean(raw.get(KEY_REMIND_WATER), defaults.remindWater()));
    }

    /** Validates and saves the whole set; invalid input throws {@link IllegalArgumentException} (400). */
    public MeterReadingScheduleSettings update(MeterReadingScheduleSettings settings) {
        if (settings == null) {
            throw new IllegalArgumentException("Die Einstellungen fehlen.");
        }
        if (settings.dayOfWeek() == null) {
            throw new IllegalArgumentException("Bitte einen Wochentag wählen.");
        }
        LocalTime time = parseTime(settings.time());
        if (time == null) {
            throw new IllegalArgumentException("Bitte eine Uhrzeit im Format HH:mm angeben.");
        }
        String entityId = settings.electricityEntityId() == null ? "" : settings.electricityEntityId().trim();
        if (!entityId.startsWith("sensor.") || entityId.length() > MAX_ENTITY_ID_LENGTH) {
            throw new IllegalArgumentException("Bitte einen Sensor für den Stromzähler angeben (sensor.…).");
        }
        MeterReadingScheduleSettings normalized = new MeterReadingScheduleSettings(settings.dayOfWeek(),
                time.format(TIME_FORMAT), settings.autoElectricity(), entityId,
                settings.remindGas(), settings.remindWater());
        Map<String, String> values = new LinkedHashMap<>();
        values.put(KEY_DAY, normalized.dayOfWeek().name());
        values.put(KEY_TIME, normalized.time());
        values.put(KEY_AUTO_ELECTRICITY, Boolean.toString(normalized.autoElectricity()));
        values.put(KEY_ELECTRICITY_ENTITY, normalized.electricityEntityId());
        values.put(KEY_REMIND_GAS, Boolean.toString(normalized.remindGas()));
        values.put(KEY_REMIND_WATER, Boolean.toString(normalized.remindWater()));
        applicationSettings.saveSettings(CATEGORY, values);
        auditService.record("meter-reading.schedule.update", values.toString());
        return normalized;
    }

    /** Parsed time of a settings record; {@code null} when it is not {@code H:mm}/{@code HH:mm}. */
    static LocalTime parseTime(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalTime.parse(raw.trim(), DateTimeFormatter.ofPattern("H:mm"));
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private static DayOfWeek readDay(String raw, DayOfWeek fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return DayOfWeek.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    private static String readTime(String raw, String fallback) {
        LocalTime time = parseTime(raw);
        return time == null ? fallback : time.format(TIME_FORMAT);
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
}
