package com.household.manager.tesla.alert;

import tools.jackson.databind.ObjectMapper;
import com.household.manager.service.ApplicationSettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Alert settings and memory in {@code application_settings} (category {@code TESLA_ALERTS}), each
 * stored as one JSON value. Reading never throws: unreadable values fall back to the defaults
 * (all alerts off, push and Telegram on).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TeslaAlertSettingsService {

    static final String CATEGORY = "TESLA_ALERTS";
    static final String CONFIG_KEY = "config";
    static final String MEMORY_KEY = "memory";

    private final ApplicationSettingsService settings;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public TeslaAlertSettings current() {
        Stored stored = null;
        try {
            String json = settings.getString(CATEGORY, CONFIG_KEY, "");
            if (json != null && !json.isBlank()) {
                stored = objectMapper.readValue(json, Stored.class);
            }
        } catch (Exception ex) {
            log.warn("Tesla alert settings unreadable, using defaults: {}", ex.getMessage());
        }
        Map<TeslaAlertType, TeslaAlertRule> rules = new EnumMap<>(TeslaAlertType.class);
        for (TeslaAlertType type : TeslaAlertType.values()) {
            TeslaAlertRule rule = stored == null || stored.rules() == null ? null : stored.rules().get(type.name());
            rules.put(type, rule == null || !isValid(type, rule) ? type.defaultRule() : rule);
        }
        return new TeslaAlertSettings(stored == null || stored.pushEnabled() == null || stored.pushEnabled(),
                stored == null || stored.telegramEnabled() == null || stored.telegramEnabled(), rules);
    }

    /** Validates and saves the complete set; types missing in {@code rules} keep their stored rule. */
    public TeslaAlertSettings update(boolean pushEnabled, boolean telegramEnabled,
                                     Map<TeslaAlertType, TeslaAlertRule> rules) {
        TeslaAlertSettings current = current();
        Map<String, TeslaAlertRule> merged = new LinkedHashMap<>();
        for (TeslaAlertType type : TeslaAlertType.values()) {
            TeslaAlertRule rule = rules != null && rules.containsKey(type) ? normalize(type, rules.get(type))
                    : current.rule(type);
            String problem = problem(type, rule);
            if (problem != null) {
                throw new IllegalArgumentException(type.getLabel() + ": " + problem);
            }
            merged.put(type.name(), rule);
        }
        try {
            settings.saveSetting(CATEGORY, CONFIG_KEY,
                    objectMapper.writeValueAsString(new Stored(pushEnabled, telegramEnabled, merged)));
        } catch (JacksonException ex) {
            throw new IllegalStateException("Tesla alert settings not serializable", ex);
        }
        return current();
    }

    public TeslaAlertMemory memory() {
        try {
            String json = settings.getString(CATEGORY, MEMORY_KEY, "");
            if (json != null && !json.isBlank()) {
                return objectMapper.readValue(json, TeslaAlertMemory.class);
            }
        } catch (Exception ex) {
            log.warn("Tesla alert memory unreadable, starting empty: {}", ex.getMessage());
        }
        return new TeslaAlertMemory();
    }

    /** Saves the memory; never throws (a lost write at worst repeats one alert after a restart). */
    public void saveMemory(TeslaAlertMemory memory) {
        try {
            settings.saveSetting(CATEGORY, MEMORY_KEY, objectMapper.writeValueAsString(memory));
        } catch (Exception ex) {
            log.warn("Tesla alert memory not saved: {}", ex.getMessage());
        }
    }

    /** Drops values the type does not use, so the stored JSON stays clean. */
    private static TeslaAlertRule normalize(TeslaAlertType type, TeslaAlertRule rule) {
        if (rule == null) {
            return type.defaultRule();
        }
        return new TeslaAlertRule(rule.enabled(),
                type.hasThreshold() ? (rule.threshold() != null ? rule.threshold() : type.getDefaultThreshold()) : null,
                type.getOptionLabel() == null ? null : (rule.option() != null ? rule.option() : type.isDefaultOption()),
                type.getDefaultTime() == null ? null : (rule.time() == null || rule.time().isBlank()
                        ? type.getDefaultTime() : rule.time().trim()),
                type.isMaintenance() ? rule.lastDoneDate() : null,
                type.maintenanceByKm() ? rule.lastDoneKm() : null);
    }

    private boolean isValid(TeslaAlertType type, TeslaAlertRule rule) {
        String problem = problem(type, rule);
        if (problem != null) {
            log.warn("Stored Tesla alert rule {} invalid ({}), using default", type, problem);
        }
        return problem == null;
    }

    /** The only validation of a rule; {@code null} when valid. */
    String problem(TeslaAlertType type, TeslaAlertRule rule) {
        if (type.hasThreshold() && rule.threshold() != null) {
            double value = rule.threshold();
            if (!Double.isFinite(value) || value < type.getThresholdMin() || value > type.getThresholdMax()) {
                return "Wert muss zwischen " + plain(type.getThresholdMin()) + " und " + plain(type.getThresholdMax())
                        + " " + type.getThresholdUnit() + " liegen.";
            }
        }
        if (rule.time() != null) {
            try {
                LocalTime.parse(rule.time());
            } catch (DateTimeParseException ex) {
                return "Uhrzeit muss im Format HH:mm sein.";
            }
        }
        if (rule.lastDoneDate() != null && rule.lastDoneDate().isAfter(LocalDate.now(clock))) {
            return "„Zuletzt erledigt“ darf nicht in der Zukunft liegen.";
        }
        if (rule.lastDoneKm() != null && (!Double.isFinite(rule.lastDoneKm()) || rule.lastDoneKm() < 0)) {
            return "Kilometerstand darf nicht negativ sein.";
        }
        return null;
    }

    private static String plain(Double value) {
        return value == Math.rint(value) ? String.valueOf(value.longValue()) : String.valueOf(value);
    }

    /** JSON shape of the stored config (rules keyed by enum name, unknown names ignored). */
    record Stored(Boolean pushEnabled, Boolean telegramEnabled, Map<String, TeslaAlertRule> rules) {
    }

}
