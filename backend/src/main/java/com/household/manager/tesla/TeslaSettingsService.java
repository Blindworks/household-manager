package com.household.manager.tesla;

import com.household.manager.audit.AuditService;
import com.household.manager.service.ApplicationSettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Tessie-Token, Fahrzeug und Abrufintervall in {@code application_settings}, Kategorie TESLA.
 * Der Token liegt im Klartext (LAN-Trade-off wie Dirigera/Tractive) und verlässt das
 * Backend nie. Lesen wirft nie: der Poller läuft jede Minute.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TeslaSettingsService {

    static final String CATEGORY = "TESLA";
    static final String KEY_TOKEN = "api_token";
    static final String KEY_VIN = "vin";
    static final String KEY_INTERVAL = "poll_interval_minutes";
    static final String KEY_IMAGE_URL = "image_url";
    static final String KEY_SOURCE = "source";
    static final String KEY_DRIVING_INTERVAL = "driving_poll_interval_minutes";
    static final String KEY_CHARGING_INTERVAL = "charging_poll_interval_minutes";
    static final int MAX_IMAGE_URL_LENGTH = 2000;

    public static final int DEFAULT_INTERVAL_MINUTES = 5;
    public static final int MIN_INTERVAL_MINUTES = 1;
    public static final int MAX_INTERVAL_MINUTES = 60;
    public static final int DEFAULT_DRIVING_INTERVAL_MINUTES = 2;
    public static final int DEFAULT_CHARGING_INTERVAL_MINUTES = 5;
    static final int MAX_TOKEN_LENGTH = 500;
    private static final Pattern VIN_PATTERN = Pattern.compile("[A-HJ-NPR-Z0-9]{17}");

    private final ApplicationSettingsService applicationSettings;
    private final AuditService auditService;

    public TeslaSettings current() {
        Map<String, String> raw;
        try {
            raw = applicationSettings.getSettingsByCategory(CATEGORY);
        } catch (Exception ex) {
            log.warn("Tesla-Einstellungen nicht lesbar: {}", ex.getMessage());
            return new TeslaSettings(null, null, DEFAULT_INTERVAL_MINUTES);
        }
        String token = blankToNull(raw.get(KEY_TOKEN));
        String vin = blankToNull(raw.get(KEY_VIN));
        return new TeslaSettings(token, vin, parseInterval(raw.get(KEY_INTERVAL)), parseImageUrl(raw.get(KEY_IMAGE_URL)),
                parseSource(raw.get(KEY_SOURCE)));
    }

    /** Faster intervals while driving or charging. Never throws: the poller asks every minute. */
    public TeslaActivePolling activePolling() {
        Map<String, String> raw;
        try {
            raw = applicationSettings.getSettingsByCategory(CATEGORY);
        } catch (Exception ex) {
            log.warn("Tesla active polling settings not readable: {}", ex.getMessage());
            return new TeslaActivePolling(DEFAULT_DRIVING_INTERVAL_MINUTES, DEFAULT_CHARGING_INTERVAL_MINUTES);
        }
        return new TeslaActivePolling(
                parseInterval(raw.get(KEY_DRIVING_INTERVAL), DEFAULT_DRIVING_INTERVAL_MINUTES),
                parseInterval(raw.get(KEY_CHARGING_INTERVAL), DEFAULT_CHARGING_INTERVAL_MINUTES));
    }

    /**
     * Saves the intervals for driving and charging.
     *
     * @param drivingMinutes  {@code null} = unchanged
     * @param chargingMinutes {@code null} = unchanged
     */
    public TeslaActivePolling updateActivePolling(Integer drivingMinutes, Integer chargingMinutes) {
        Map<String, String> values = new HashMap<>();
        if (drivingMinutes != null) {
            values.put(KEY_DRIVING_INTERVAL, String.valueOf(validInterval(drivingMinutes, "Fahren")));
        }
        if (chargingMinutes != null) {
            values.put(KEY_CHARGING_INTERVAL, String.valueOf(validInterval(chargingMinutes, "Laden")));
        }
        if (values.isEmpty()) {
            return activePolling();
        }
        applicationSettings.saveSettings(CATEGORY, values);
        TeslaActivePolling saved = activePolling();
        auditService.record("tesla.settings.update", "abruf beim fahren=" + saved.drivingMinutes()
                + " min, beim laden=" + saved.chargingMinutes() + " min");
        return saved;
    }

    private static int validInterval(int minutes, String label) {
        if (minutes < MIN_INTERVAL_MINUTES || minutes > MAX_INTERVAL_MINUTES) {
            throw new IllegalArgumentException("Das Abrufintervall beim " + label + " muss zwischen "
                    + MIN_INTERVAL_MINUTES + " und " + MAX_INTERVAL_MINUTES + " Minuten liegen.");
        }
        return minutes;
    }

    /**
     * Speichert die Einstellungen.
     *
     * @param apiToken {@code null} = Token unverändert lassen, leer = Token entfernen
     * @param imageUrl leer = Bild automatisch aus Teslas Konfigurator
     */
    public TeslaSettings update(String apiToken, String vin, int pollIntervalMinutes, String imageUrl) {
        return update(apiToken, vin, pollIntervalMinutes, imageUrl, null);
    }

    /**
     * Saves the settings.
     *
     * @param source {@code null} = keep the current source
     */
    public TeslaSettings update(String apiToken, String vin, int pollIntervalMinutes, String imageUrl,
                                TeslaSource source) {
        if (pollIntervalMinutes < MIN_INTERVAL_MINUTES || pollIntervalMinutes > MAX_INTERVAL_MINUTES) {
            throw new IllegalArgumentException("Das Abrufintervall muss zwischen " + MIN_INTERVAL_MINUTES
                    + " und " + MAX_INTERVAL_MINUTES + " Minuten liegen.");
        }
        String normalizedVin = blankToNull(vin);
        if (normalizedVin != null) {
            normalizedVin = normalizedVin.trim().toUpperCase(java.util.Locale.ROOT);
            if (!VIN_PATTERN.matcher(normalizedVin).matches()) {
                throw new IllegalArgumentException("Die Fahrgestellnummer muss 17 Zeichen lang sein.");
            }
        }
        String normalizedImageUrl = blankToNull(imageUrl);
        if (normalizedImageUrl != null && !isValidImageUrl(normalizedImageUrl)) {
            throw new IllegalArgumentException("Die Bildadresse muss mit https:// beginnen und darf höchstens "
                    + MAX_IMAGE_URL_LENGTH + " Zeichen lang sein.");
        }
        Map<String, String> values = new HashMap<>();
        values.put(KEY_IMAGE_URL, normalizedImageUrl == null ? "" : normalizedImageUrl);
        values.put(KEY_VIN, normalizedVin == null ? "" : normalizedVin);
        values.put(KEY_INTERVAL, String.valueOf(pollIntervalMinutes));
        String tokenChange = "unverändert";
        if (apiToken != null) {
            String trimmed = apiToken.trim();
            if (trimmed.length() > MAX_TOKEN_LENGTH) {
                throw new IllegalArgumentException("Der Token ist zu lang.");
            }
            values.put(KEY_TOKEN, trimmed);
            tokenChange = trimmed.isEmpty() ? "entfernt" : "neu";
        }
        if (source != null) {
            values.put(KEY_SOURCE, source.name());
        }
        applicationSettings.saveSettings(CATEGORY, values);
        auditService.record("tesla.settings.update", (source == null ? "" : "quelle=" + source.name() + ", ")
                + "vin=" + (normalizedVin == null ? "auto" : normalizedVin)
                + ", intervall=" + pollIntervalMinutes + " min, token=" + tokenChange
                + ", bild=" + (normalizedImageUrl == null ? "auto" : "eigene Adresse"));
        return current();
    }

    private static int parseInterval(String raw) {
        return parseInterval(raw, DEFAULT_INTERVAL_MINUTES);
    }

    private static int parseInterval(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value >= MIN_INTERVAL_MINUTES && value <= MAX_INTERVAL_MINUTES) {
                return value;
            }
        } catch (NumberFormatException ignored) {
            // fällt auf den Default zurück
        }
        log.warn("Ungültiges Tesla-Abrufintervall '{}', nutze {}", raw, fallback);
        return fallback;
    }

    private static TeslaSource parseSource(String raw) {
        if (raw == null || raw.isBlank()) {
            return TeslaSource.TESSIE;
        }
        try {
            return TeslaSource.valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            log.warn("Unknown Tesla source '{}', using Tessie", raw);
            return TeslaSource.TESSIE;
        }
    }

    private static String parseImageUrl(String raw) {
        String value = blankToNull(raw);
        if (value == null) {
            return null;
        }
        if (!isValidImageUrl(value)) {
            log.warn("Ungültige Tesla-Bildadresse in den Einstellungen, nutze das Konfiguratorbild");
            return null;
        }
        return value;
    }

    /** Nur https und eine echte Hostangabe; das Backend lädt die Adresse selbst (nur ADMIN darf sie setzen). */
    static boolean isValidImageUrl(String value) {
        if (value.length() > MAX_IMAGE_URL_LENGTH) {
            return false;
        }
        try {
            java.net.URI uri = java.net.URI.create(value);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && !uri.getHost().isBlank();
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
