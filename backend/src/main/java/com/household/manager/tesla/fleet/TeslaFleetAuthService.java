package com.household.manager.tesla.fleet;

import com.fasterxml.jackson.databind.JsonNode;
import com.household.manager.audit.AuditService;
import com.household.manager.tesla.TeslaException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * OAuth with Tesla: the user signs in once (authorization code), afterwards the backend keeps
 * the access token fresh with the refresh token. Tesla rotates the refresh token on every use
 * (single use, valid for three months), so the new one is stored before the access token is
 * handed out. Also registers the app's domain with Tesla (partner token, once per region).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TeslaFleetAuthService {

    /** Scopes of the user token: vehicle data, location, commands, charging. */
    static final String USER_SCOPES =
            "openid offline_access vehicle_device_data vehicle_location vehicle_cmds vehicle_charging_cmds";
    static final String PARTNER_SCOPES = "openid vehicle_device_data vehicle_location vehicle_cmds vehicle_charging_cmds";
    /** Refresh this long before the access token runs out. */
    static final Duration REFRESH_MARGIN = Duration.ofMinutes(5);

    private static final SecureRandom RANDOM = new SecureRandom();

    private final TeslaFleetSettingsService settingsService;
    private final TeslaFleetProperties properties;
    private final FleetApiClient client;
    private final AuditService auditService;
    private final Clock clock;

    public boolean isConnected() {
        return settingsService.tokens().present();
    }

    /** URL of Tesla's sign-in page; remembers a random state to check in the callback. */
    public String authorizationUrl() {
        TeslaFleetSettings settings = requireSettings();
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        String state = HexFormat.of().formatHex(bytes);
        settingsService.saveOauthState(state);
        Map<String, String> query = new LinkedHashMap<>();
        query.put("response_type", "code");
        query.put("client_id", settings.clientId());
        query.put("redirect_uri", settings.redirectUri());
        query.put("scope", USER_SCOPES);
        query.put("state", state);
        query.put("locale", "de-DE");
        query.put("prompt_missing_scopes", "true");
        return properties.getAuthorizeUrl() + "?" + query.entrySet().stream()
                .map(e -> encode(e.getKey()) + "=" + encode(e.getValue()))
                .collect(Collectors.joining("&"));
    }

    /** Callback from Tesla: checks the state and exchanges the code for tokens. */
    public synchronized void completeAuthorization(String code, String state) {
        String expected = settingsService.oauthState().orElse(null);
        if (expected == null || state == null || !expected.equals(state)) {
            throw new IllegalArgumentException("Die Anmeldung passt nicht zur gestarteten Anfrage – bitte erneut verbinden.");
        }
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Tesla hat keinen Anmeldecode geliefert.");
        }
        settingsService.saveOauthState(null);
        TeslaFleetSettings settings = requireSettings();
        Map<String, String> form = new LinkedHashMap<>();
        form.put("grant_type", "authorization_code");
        form.put("client_id", settings.clientId());
        form.put("client_secret", settings.clientSecret());
        form.put("code", code);
        form.put("audience", settings.region().getBaseUrl());
        form.put("redirect_uri", settings.redirectUri());
        storeTokens(client.token(form), null);
        auditService.record("tesla.fleet.connect", "region=" + settings.region());
    }

    /** Valid access token, refreshed when it expires within {@link #REFRESH_MARGIN}. */
    public synchronized String accessToken() {
        TeslaFleetTokens tokens = settingsService.tokens();
        if (!tokens.present()) {
            throw new IllegalStateException("Tesla ist nicht verbunden (Admin → Tesla → Mit Tesla verbinden).");
        }
        Instant now = clock.instant();
        if (tokens.accessToken() != null && tokens.accessExpiresAt() != null
                && now.isBefore(tokens.accessExpiresAt().minus(REFRESH_MARGIN))) {
            return tokens.accessToken();
        }
        TeslaFleetSettings settings = settingsService.current();
        if (settings.clientId() == null) {
            throw new IllegalStateException("Tesla-Client-ID fehlt (Admin → Tesla).");
        }
        Map<String, String> form = new LinkedHashMap<>();
        form.put("grant_type", "refresh_token");
        form.put("client_id", settings.clientId());
        form.put("refresh_token", tokens.refreshToken());
        JsonNode response;
        try {
            response = client.token(form);
        } catch (TeslaException ex) {
            throw new TeslaException("Tesla-Anmeldung abgelaufen – bitte unter Admin → Tesla neu verbinden ("
                    + ex.getMessage() + ")", ex);
        }
        return storeTokens(response, tokens.refreshToken());
    }

    /** Registers the app domain with Tesla; needs the public key to be reachable on that domain. */
    public void registerDomain() {
        TeslaFleetSettings settings = requireSettings();
        Map<String, String> form = new LinkedHashMap<>();
        form.put("grant_type", "client_credentials");
        form.put("client_id", settings.clientId());
        form.put("client_secret", settings.clientSecret());
        form.put("scope", PARTNER_SCOPES);
        form.put("audience", settings.region().getBaseUrl());
        String partnerToken = client.token(form).path("access_token").asText(null);
        if (partnerToken == null || partnerToken.isBlank()) {
            throw new TeslaException("Tesla hat kein Partner-Token geliefert.");
        }
        client.registerPartner(settings.region(), partnerToken, settings.appDomain());
        settingsService.saveRegistration(settings.appDomain(), clock.instant());
        auditService.record("tesla.fleet.register", "domain=" + settings.appDomain() + ", region=" + settings.region());
    }

    public void disconnect() {
        settingsService.clearTokens();
        auditService.record("tesla.fleet.disconnect", "");
    }

    private String storeTokens(JsonNode response, String previousRefreshToken) {
        String access = response.path("access_token").asText(null);
        String refresh = response.path("refresh_token").asText(previousRefreshToken);
        long expiresIn = response.path("expires_in").asLong(0);
        if (access == null || access.isBlank() || refresh == null || refresh.isBlank()) {
            throw new TeslaException("Tesla hat keine vollständigen Zugangsdaten geliefert.");
        }
        Instant expiresAt = clock.instant().plusSeconds(expiresIn > 0 ? expiresIn : 3600);
        settingsService.saveTokens(new TeslaFleetTokens(access, refresh, expiresAt));
        return access;
    }

    private TeslaFleetSettings requireSettings() {
        TeslaFleetSettings settings = settingsService.current();
        if (!settings.hasCredentials()) {
            throw new IllegalStateException("Bitte zuerst Client-ID und Client-Secret eintragen und speichern.");
        }
        if (settings.appDomain() == null) {
            throw new IllegalStateException("Bitte zuerst die Domain eintragen und speichern.");
        }
        return settings;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
