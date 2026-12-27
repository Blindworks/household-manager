package com.household.manager.washerdryer;

import com.household.manager.audit.AuditService;
import com.household.manager.push.PushNotificationService;
import com.household.manager.service.ApplicationSettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Counts finished washes and reminds of the drum cleaning program. Stored in
 * {@code application_settings}, category {@value #CATEGORY}, so the count survives restarts.
 *
 * <p>The default threshold lies between the manufacturers' advice: LG 20 washes, Samsung
 * 40 washes, Bosch every three months (about 36 washes at three per week).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class WashCounterService {

    static final String CATEGORY = "WASH_COUNTER";
    static final String KEY_SINCE_CLEANING = "washes_since_cleaning";
    static final String KEY_TOTAL = "total_washes";
    static final String KEY_THRESHOLD = "cleaning_threshold";
    static final String KEY_PUSH_ENABLED = "push_enabled";
    static final String KEY_NOTIFIED = "notified";
    static final String KEY_LAST_CLEANED_AT = "last_cleaned_at";
    static final String KEY_LAST_RUN = "last_counted_run";

    static final int DEFAULT_THRESHOLD = 30;
    static final int MIN_THRESHOLD = 5;
    static final int MAX_THRESHOLD = 200;
    static final int MAX_COUNT = 10_000;

    /**
     * A washer run that turns into a dryer run after this long was a complete wash, followed
     * by the dryer before the plug went quiet. Shorter ones are a dryer that started slowly.
     */
    static final Duration MIN_WASH_BEFORE_DRYER = Duration.ofMinutes(15);

    private final ApplicationSettingsService applicationSettings;
    private final AuditService auditService;
    private final PushNotificationService pushService;
    private final WasherDryerEntityReporter reporter;
    private final Clock clock;

    /** Only definition of "a wash has just finished" between two detection steps. */
    static boolean isWashFinished(WasherDryerState previous, WasherDryerState next, LocalDateTime now) {
        if (previous.mode() != MachineMode.WASHER) {
            return false;
        }
        return switch (next.mode()) {
            case OFF -> next.lastFinished() == MachineMode.WASHER;
            case DRYER -> Duration.between(previous.runningSince(), now).compareTo(MIN_WASH_BEFORE_DRYER) >= 0;
            default -> false;
        };
    }

    /** Current count; an unreadable single value falls back to its default. */
    public WashCount current() {
        return parse(applicationSettings.getSettingsByCategory(CATEGORY));
    }

    /**
     * Counts the wash that finished between the two steps, if any. Never throws: the
     * detection must go on. A run is counted once, identified by its start.
     */
    public synchronized void onDetectionStep(WasherDryerState previous, WasherDryerState next) {
        try {
            if (isWashFinished(previous, next, LocalDateTime.now(clock))) {
                countWash(previous.runningSince());
            }
        } catch (RuntimeException ex) {
            log.warn("Finished wash could not be counted", ex);
        }
    }

    private void countWash(LocalDateTime runStart) {
        String run = format(runStart);
        Map<String, String> raw = applicationSettings.getSettingsByCategory(CATEGORY);
        if (run.equals(raw.get(KEY_LAST_RUN))) {
            return;
        }
        WashCount before = parse(raw);
        WashCount count = new WashCount(before.washesSinceCleaning() + 1, before.totalWashes() + 1,
                before.threshold(), before.pushEnabled(), before.lastCleanedAt());
        boolean notify = count.isCleaningDue() && !Boolean.parseBoolean(raw.get(KEY_NOTIFIED));

        Map<String, String> values = new LinkedHashMap<>();
        values.put(KEY_SINCE_CLEANING, Integer.toString(count.washesSinceCleaning()));
        values.put(KEY_TOTAL, Integer.toString(count.totalWashes()));
        values.put(KEY_LAST_RUN, run);
        if (notify) {
            values.put(KEY_NOTIFIED, "true");
        }
        applicationSettings.saveSettings(CATEGORY, values);
        log.info("Wash finished: {} of {} until the drum cleaning", count.washesSinceCleaning(), count.threshold());
        if (notify && count.pushEnabled()) {
            // Push services may take seconds per device, the detection must not wait for them
            Thread.startVirtualThread(() -> pushService.sendToAll("Trommelreinigung fällig",
                    "Die Waschmaschine hat " + count.washesSinceCleaning()
                            + " Waschgänge hinter sich. Bitte einmal das Programm Trommelreinigung starten."));
        }
        reporter.reportWashCount(count);
    }

    /** Starts counting from zero after the cleaning program. */
    public synchronized WashCount markDrumCleaned() {
        WashCount before = current();
        applicationSettings.saveSettings(CATEGORY, Map.of(
                KEY_SINCE_CLEANING, "0",
                KEY_NOTIFIED, "false",
                KEY_LAST_CLEANED_AT, format(LocalDateTime.now(clock))));
        auditService.record("washer.drum-cleaned", "nach " + before.washesSinceCleaning() + " Waschgängen");
        return reportCurrent();
    }

    /** Invalid input throws {@link IllegalArgumentException} (400). */
    public synchronized WashCount update(WashCountUpdateRequest request) {
        if (request.threshold() < MIN_THRESHOLD || request.threshold() > MAX_THRESHOLD) {
            throw new IllegalArgumentException("Die Anzahl bis zur Trommelreinigung muss zwischen "
                    + MIN_THRESHOLD + " und " + MAX_THRESHOLD + " liegen.");
        }
        Integer corrected = request.washesSinceCleaning();
        if (corrected != null && !isValidCount(corrected)) {
            throw new IllegalArgumentException("Die Waschgänge müssen zwischen 0 und " + MAX_COUNT + " liegen.");
        }
        int washes = corrected != null ? corrected : current().washesSinceCleaning();
        Map<String, String> values = new LinkedHashMap<>();
        values.put(KEY_THRESHOLD, Integer.toString(request.threshold()));
        values.put(KEY_PUSH_ENABLED, Boolean.toString(request.pushEnabled()));
        if (corrected != null) {
            values.put(KEY_SINCE_CLEANING, corrected.toString());
        }
        if (washes < request.threshold()) {
            values.put(KEY_NOTIFIED, "false");
        }
        applicationSettings.saveSettings(CATEGORY, values);
        auditService.record("washer.wash-count.update", values.toString());
        return reportCurrent();
    }

    /** Mirrors the stored count as entities. */
    public WashCount reportCurrent() {
        WashCount count = current();
        reporter.reportWashCount(count);
        return count;
    }

    private static WashCount parse(Map<String, String> raw) {
        int threshold = readInt(raw.get(KEY_THRESHOLD), DEFAULT_THRESHOLD);
        String push = raw.get(KEY_PUSH_ENABLED);
        return new WashCount(
                Math.max(0, readInt(raw.get(KEY_SINCE_CLEANING), 0)),
                Math.max(0, readInt(raw.get(KEY_TOTAL), 0)),
                threshold < MIN_THRESHOLD || threshold > MAX_THRESHOLD ? DEFAULT_THRESHOLD : threshold,
                push == null || Boolean.parseBoolean(push.trim()),
                readTime(raw.get(KEY_LAST_CLEANED_AT)));
    }

    private static boolean isValidCount(int count) {
        return count >= 0 && count <= MAX_COUNT;
    }

    private static String format(LocalDateTime time) {
        return time.truncatedTo(ChronoUnit.SECONDS).format(WasherDryerEntityReporter.TIME_FORMAT);
    }

    private static int readInt(String raw, int fallback) {
        try {
            return raw == null ? fallback : Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static LocalDateTime readTime(String raw) {
        try {
            return raw == null ? null : LocalDateTime.parse(raw.trim(), WasherDryerEntityReporter.TIME_FORMAT);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }
}
