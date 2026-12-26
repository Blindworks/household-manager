package com.household.manager.tablet;

import com.household.manager.audit.AuditService;
import com.household.manager.common.TimeWindow;
import com.household.manager.service.ApplicationSettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Night rest of the wall tablet: only definition of "motion must not wake the display now".
 * Stored in {@code application_settings}, category {@value #CATEGORY}.
 *
 * <p>Reading never throws, because every presence report of the tablet asks for the status.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TabletNightService {

    static final String CATEGORY = "TABLET_NIGHT";
    static final String KEY_ENABLED = "enabled";
    static final String KEY_FROM = "from";
    static final String KEY_TO = "to";
    static final String KEY_BRIGHTNESS = "brightness_percent";
    static final String KEY_PAUSED_UNTIL = "paused_until";
    static final int MIN_BRIGHTNESS = 1;
    static final int MAX_BRIGHTNESS = 100;

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private final ApplicationSettingsService applicationSettings;
    private final AuditService auditService;
    private final Clock clock;

    public TabletNightSettings settings() {
        return parseSettings(readRaw());
    }

    public TabletNightStatus status() {
        Map<String, String> raw = readRaw();
        TabletNightSettings settings = parseSettings(raw);
        boolean night = settings.enabled() && window(settings).contains(LocalTime.now(clock));
        boolean paused = night && clock.instant().isBefore(parsePausedUntil(raw.get(KEY_PAUSED_UNTIL)));
        return new TabletNightStatus(night && !paused, paused, settings.to(), settings.brightnessPercent());
    }

    /** Invalid input throws {@link IllegalArgumentException} (400). */
    public TabletNightSettings update(TabletNightSettings request) {
        LocalTime from = request == null ? null : parseTime(request.from());
        LocalTime to = request == null ? null : parseTime(request.to());
        if (from == null || to == null) {
            throw new IllegalArgumentException("Bitte Beginn und Ende im Format HH:mm angeben.");
        }
        if (from.equals(to)) {
            throw new IllegalArgumentException("Beginn und Ende dürfen nicht gleich sein.");
        }
        if (!isValidBrightness(request.brightnessPercent())) {
            throw new IllegalArgumentException("Die Helligkeit muss zwischen " + MIN_BRIGHTNESS
                    + " und " + MAX_BRIGHTNESS + " Prozent liegen.");
        }
        Map<String, String> values = new LinkedHashMap<>();
        values.put(KEY_ENABLED, Boolean.toString(request.enabled()));
        values.put(KEY_FROM, from.format(TIME_FORMAT));
        values.put(KEY_TO, to.format(TIME_FORMAT));
        values.put(KEY_BRIGHTNESS, Integer.toString(request.brightnessPercent()));
        applicationSettings.saveSettings(CATEGORY, values);
        auditService.record("tablet.night.settings.update", values.toString());
        return new TabletNightSettings(request.enabled(), values.get(KEY_FROM), values.get(KEY_TO),
                request.brightnessPercent());
    }

    /** Lifts the night rest until the end of the current night; outside the night nothing happens. */
    public TabletNightStatus pause() {
        TabletNightStatus status = status();
        if (!status.active()) {
            return status;
        }
        savePausedUntil(nextOccurrence(LocalTime.parse(status.endsAt())));
        auditService.record("tablet.night.pause", "bis " + status.endsAt());
        return status();
    }

    public TabletNightStatus resume() {
        if (status().paused()) {
            savePausedUntil(Instant.EPOCH);
            auditService.record("tablet.night.resume", null);
        }
        return status();
    }

    private void savePausedUntil(Instant until) {
        applicationSettings.saveSettings(CATEGORY, Map.of(KEY_PAUSED_UNTIL, until.toString()));
    }

    private Instant nextOccurrence(LocalTime time) {
        ZonedDateTime now = ZonedDateTime.now(clock);
        ZonedDateTime today = now.with(time);
        return (today.isAfter(now) ? today : today.plusDays(1)).toInstant();
    }

    private Map<String, String> readRaw() {
        try {
            return applicationSettings.getSettingsByCategory(CATEGORY);
        } catch (RuntimeException ex) {
            log.warn("Tablet night settings could not be read, using defaults", ex);
            return Map.of();
        }
    }

    private static TabletNightSettings parseSettings(Map<String, String> raw) {
        TabletNightSettings defaults = TabletNightSettings.defaults();
        String enabled = raw.get(KEY_ENABLED);
        LocalTime from = parseTime(raw.get(KEY_FROM));
        LocalTime to = parseTime(raw.get(KEY_TO));
        return new TabletNightSettings(
                enabled == null ? defaults.enabled() : Boolean.parseBoolean(enabled.trim()),
                from == null ? defaults.from() : from.format(TIME_FORMAT),
                to == null ? defaults.to() : to.format(TIME_FORMAT),
                parseBrightness(raw.get(KEY_BRIGHTNESS), defaults.brightnessPercent()));
    }

    private static TimeWindow window(TabletNightSettings settings) {
        return new TimeWindow(LocalTime.parse(settings.from()), LocalTime.parse(settings.to()));
    }

    private static LocalTime parseTime(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return LocalTime.parse(raw.trim(), TIME_FORMAT);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private static Instant parsePausedUntil(String raw) {
        try {
            return raw == null ? Instant.EPOCH : Instant.parse(raw.trim());
        } catch (DateTimeParseException ex) {
            return Instant.EPOCH;
        }
    }

    private static int parseBrightness(String raw, int fallback) {
        try {
            int percent = raw == null ? fallback : Integer.parseInt(raw.trim());
            return isValidBrightness(percent) ? percent : fallback;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static boolean isValidBrightness(int percent) {
        return percent >= MIN_BRIGHTNESS && percent <= MAX_BRIGHTNESS;
    }
}
