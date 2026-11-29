package com.household.manager.tesla.fleet;

import com.household.manager.audit.AuditService;
import com.household.manager.service.ApplicationSettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Settings and internal state of the direct Tesla connection in {@code application_settings},
 * category {@value #CATEGORY}: the user's app credentials, the OAuth tokens, the generated
 * keys and certificates and what was registered with Tesla. Secrets are stored in plain text
 * (LAN trade-off like Dirigera/Tractive) and never leave the backend. Reading never throws.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TeslaFleetSettingsService {

    static final String CATEGORY = "TESLA_FLEET";

    static final String KEY_CLIENT_ID = "client_id";
    static final String KEY_CLIENT_SECRET = "client_secret";
    static final String KEY_REGION = "region";
    static final String KEY_APP_DOMAIN = "app_domain";
    static final String KEY_TELEMETRY_HOST = "telemetry_hostname";
    static final String KEY_TELEMETRY_PORT = "telemetry_port";

    static final String KEY_ACCESS_TOKEN = "access_token";
    static final String KEY_REFRESH_TOKEN = "refresh_token";
    static final String KEY_ACCESS_EXPIRES = "access_expires_at";
    static final String KEY_OAUTH_STATE = "oauth_state";

    public static final String KEY_FLEET_PRIVATE_KEY = "fleet_private_key";
    public static final String KEY_PROXY_TLS_CERT = "proxy_tls_cert";
    public static final String KEY_PROXY_TLS_KEY = "proxy_tls_key";
    public static final String KEY_TELEMETRY_CA_CERT = "telemetry_ca_cert";
    public static final String KEY_TELEMETRY_CA_KEY = "telemetry_ca_key";
    public static final String KEY_TELEMETRY_SERVER_CERT = "telemetry_server_cert";
    public static final String KEY_TELEMETRY_SERVER_KEY = "telemetry_server_key";
    public static final String KEY_TELEMETRY_SERVER_HOST = "telemetry_server_host";

    static final String KEY_REGISTERED_DOMAIN = "registered_domain";
    static final String KEY_REGISTERED_AT = "registered_at";
    static final String KEY_TELEMETRY_VIN = "telemetry_vin";
    static final String KEY_TELEMETRY_EXPIRES = "telemetry_expires_at";
    static final String KEY_TELEMETRY_TARGET = "telemetry_target";

    public static final int DEFAULT_TELEMETRY_PORT = 8444;
    static final int MAX_CLIENT_ID_LENGTH = 200;
    static final int MAX_SECRET_LENGTH = 500;
    private static final Pattern HOST_PATTERN = Pattern.compile(
            "(?=.{1,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}");

    private final ApplicationSettingsService applicationSettings;
    private final AuditService auditService;

    public TeslaFleetSettings current() {
        Map<String, String> raw = raw();
        return new TeslaFleetSettings(
                blankToNull(raw.get(KEY_CLIENT_ID)),
                blankToNull(raw.get(KEY_CLIENT_SECRET)),
                parseRegion(raw.get(KEY_REGION)),
                blankToNull(raw.get(KEY_APP_DOMAIN)),
                blankToNull(raw.get(KEY_TELEMETRY_HOST)),
                parsePort(raw.get(KEY_TELEMETRY_PORT)));
    }

    /**
     * Saves the user settings.
     *
     * @param clientSecret {@code null} = keep, empty = remove
     */
    public TeslaFleetSettings update(String clientId, String clientSecret, TeslaFleetRegion region,
                                     String appDomain, String telemetryHostname, Integer telemetryPort) {
        String id = blankToNull(clientId);
        if (id != null && id.length() > MAX_CLIENT_ID_LENGTH) {
            throw new IllegalArgumentException("Die Client-ID ist zu lang.");
        }
        String domain = normalizeHost(appDomain, "Die Domain");
        String telemetryHost = normalizeHost(telemetryHostname, "Der Telemetrie-Hostname");
        int port = telemetryPort == null ? DEFAULT_TELEMETRY_PORT : telemetryPort;
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Der Telemetrie-Port muss zwischen 1 und 65535 liegen.");
        }
        Map<String, String> values = new HashMap<>();
        values.put(KEY_CLIENT_ID, id == null ? "" : id);
        values.put(KEY_REGION, (region == null ? TeslaFleetRegion.EU : region).name());
        values.put(KEY_APP_DOMAIN, domain == null ? "" : domain);
        values.put(KEY_TELEMETRY_HOST, telemetryHost == null ? "" : telemetryHost);
        values.put(KEY_TELEMETRY_PORT, String.valueOf(port));
        String secretChange = "unverändert";
        if (clientSecret != null) {
            String trimmed = clientSecret.trim();
            if (trimmed.length() > MAX_SECRET_LENGTH) {
                throw new IllegalArgumentException("Das Client-Secret ist zu lang.");
            }
            values.put(KEY_CLIENT_SECRET, trimmed);
            secretChange = trimmed.isEmpty() ? "entfernt" : "neu";
        }
        applicationSettings.saveSettings(CATEGORY, values);
        auditService.record("tesla.fleet.settings.update", "clientId=" + (id == null ? "-" : id)
                + ", secret=" + secretChange + ", region=" + values.get(KEY_REGION)
                + ", domain=" + (domain == null ? "-" : domain)
                + ", telemetrie=" + (telemetryHost == null ? "-" : telemetryHost + ":" + port));
        return current();
    }

    public TeslaFleetTokens tokens() {
        Map<String, String> raw = raw();
        return new TeslaFleetTokens(blankToNull(raw.get(KEY_ACCESS_TOKEN)), blankToNull(raw.get(KEY_REFRESH_TOKEN)),
                parseInstant(raw.get(KEY_ACCESS_EXPIRES)));
    }

    public void saveTokens(TeslaFleetTokens tokens) {
        Map<String, String> values = new HashMap<>();
        values.put(KEY_ACCESS_TOKEN, nullToEmpty(tokens.accessToken()));
        values.put(KEY_REFRESH_TOKEN, nullToEmpty(tokens.refreshToken()));
        values.put(KEY_ACCESS_EXPIRES, tokens.accessExpiresAt() == null
                ? "" : String.valueOf(tokens.accessExpiresAt().getEpochSecond()));
        applicationSettings.saveSettings(CATEGORY, values);
    }

    public void clearTokens() {
        saveTokens(new TeslaFleetTokens(null, null, null));
        put(KEY_TELEMETRY_VIN, null);
        put(KEY_TELEMETRY_EXPIRES, null);
        put(KEY_TELEMETRY_TARGET, null);
    }

    public Optional<String> oauthState() {
        return Optional.ofNullable(blankToNull(raw().get(KEY_OAUTH_STATE)));
    }

    public void saveOauthState(String state) {
        put(KEY_OAUTH_STATE, state);
    }

    /** Generated key material and other internal values by key; empty when missing. */
    public Optional<String> value(String key) {
        return Optional.ofNullable(blankToNull(raw().get(key)));
    }

    public void put(String key, String value) {
        applicationSettings.saveSetting(CATEGORY, key, nullToEmpty(value));
    }

    public void putAll(Map<String, String> values) {
        Map<String, String> copy = new HashMap<>();
        values.forEach((k, v) -> copy.put(k, nullToEmpty(v)));
        applicationSettings.saveSettings(CATEGORY, copy);
    }

    public Optional<String> registeredDomain() {
        return value(KEY_REGISTERED_DOMAIN);
    }

    public Optional<Instant> registeredAt() {
        return Optional.ofNullable(parseInstant(raw().get(KEY_REGISTERED_AT)));
    }

    public void saveRegistration(String domain, Instant at) {
        putAll(Map.of(KEY_REGISTERED_DOMAIN, domain, KEY_REGISTERED_AT, String.valueOf(at.getEpochSecond())));
    }

    /** What the car was last told to stream to: VIN, target ({@code host:port}) and expiry. */
    public Optional<TelemetryRegistration> telemetryRegistration() {
        Map<String, String> raw = raw();
        String vin = blankToNull(raw.get(KEY_TELEMETRY_VIN));
        Instant expires = parseInstant(raw.get(KEY_TELEMETRY_EXPIRES));
        if (vin == null || expires == null) {
            return Optional.empty();
        }
        return Optional.of(new TelemetryRegistration(vin, blankToNull(raw.get(KEY_TELEMETRY_TARGET)), expires));
    }

    public void saveTelemetryRegistration(TelemetryRegistration registration) {
        putAll(Map.of(KEY_TELEMETRY_VIN, registration.vin(),
                KEY_TELEMETRY_TARGET, nullToEmpty(registration.target()),
                KEY_TELEMETRY_EXPIRES, String.valueOf(registration.expiresAt().getEpochSecond())));
    }

    /** Telemetry configuration sent to a car. */
    public record TelemetryRegistration(String vin, String target, Instant expiresAt) {
    }

    private Map<String, String> raw() {
        try {
            return applicationSettings.getSettingsByCategory(CATEGORY);
        } catch (Exception ex) {
            log.warn("Tesla Fleet settings not readable: {}", ex.getMessage());
            return Map.of();
        }
    }

    private static String normalizeHost(String value, String label) {
        String host = blankToNull(value);
        if (host == null) {
            return null;
        }
        host = host.toLowerCase(Locale.ROOT);
        if (host.startsWith("https://")) {
            host = host.substring("https://".length());
        }
        while (host.endsWith("/")) {
            host = host.substring(0, host.length() - 1);
        }
        if (!HOST_PATTERN.matcher(host).matches()) {
            throw new IllegalArgumentException(label + " muss ein Hostname wie home.example.org sein.");
        }
        return host;
    }

    private static TeslaFleetRegion parseRegion(String raw) {
        if (raw == null || raw.isBlank()) {
            return TeslaFleetRegion.EU;
        }
        try {
            return TeslaFleetRegion.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            log.warn("Unknown Tesla Fleet region '{}', using EU", raw);
            return TeslaFleetRegion.EU;
        }
    }

    private static int parsePort(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_TELEMETRY_PORT;
        }
        try {
            int port = Integer.parseInt(raw.trim());
            if (port >= 1 && port <= 65535) {
                return port;
            }
        } catch (NumberFormatException ignored) {
            // falls back to the default
        }
        log.warn("Invalid Tesla telemetry port '{}', using {}", raw, DEFAULT_TELEMETRY_PORT);
        return DEFAULT_TELEMETRY_PORT;
    }

    private static Instant parseInstant(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Instant.ofEpochSecond(Long.parseLong(raw.trim()));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
