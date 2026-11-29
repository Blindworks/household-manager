package com.household.manager.tesla.fleet;

import com.fasterxml.jackson.databind.JsonNode;
import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.fleet.dto.TeslaFleetSettingsRequest;
import com.household.manager.tesla.fleet.dto.TeslaFleetStatusResponse;
import com.household.manager.tesla.fleet.dto.TeslaFleetUsageResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * Admin page "Tesla direkt": app credentials, domain registration, sign-in, telemetry.
 * ADMIN through the method-less {@code /v1/tesla/settings/**} matcher in {@code SecurityConfig}.
 */
@RestController
@RequestMapping("/v1/tesla/settings/fleet")
@RequiredArgsConstructor
@Slf4j
public class TeslaFleetController {

    private final TeslaFleetSettingsService settingsService;
    private final TeslaFleetAuthService authService;
    private final TeslaKeyMaterial keyMaterial;
    private final TeslaTelemetryService telemetryService;
    private final TeslaVehicleService vehicleService;
    private final TeslaFleetUsageService usageService;
    private final Clock clock;

    /** Billed Fleet API requests of this month and what they cost. */
    @GetMapping("/usage")
    public TeslaFleetUsageResponse usage() {
        return usageService.usage(vehicleService.fleetPollInterval());
    }

    @GetMapping
    public TeslaFleetStatusResponse status() {
        TeslaFleetSettings settings = settingsService.current();
        var registration = settingsService.telemetryRegistration().orElse(null);
        String certHost = keyMaterial.telemetryCertificateHost().orElse(null);
        String currentTarget = settings.hasTelemetryHost()
                ? settings.telemetryHostname() + ":" + settings.telemetryPort() : null;
        boolean restartHint = registration != null && currentTarget != null
                && !currentTarget.equals(registration.target());
        String domain = settings.appDomain();
        return new TeslaFleetStatusResponse(
                settings.clientId(),
                settings.clientSecret() != null,
                settings.region(),
                domain,
                settings.telemetryHostname(),
                settings.telemetryPort(),
                settings.redirectUri(),
                domain == null ? null : "https://" + domain + "/.well-known/appspecific/com.tesla.3p.public-key.pem",
                domain == null ? null : "https://tesla.com/_ak/" + domain,
                keyMaterial.isReady(),
                keyMaterial.lastError(),
                settingsService.registeredDomain().orElse(null),
                local(settingsService.registeredAt().orElse(null)),
                authService.isConnected(),
                certHost,
                registration == null ? null : registration.vin(),
                registration == null ? null : registration.target(),
                registration == null ? null : local(registration.expiresAt()),
                restartHint,
                local(vehicleService.lastTelemetryAt()));
    }

    @PutMapping
    public TeslaFleetStatusResponse update(@RequestBody TeslaFleetSettingsRequest request) {
        settingsService.update(request.clientId(), request.clientSecret(), request.region(), request.appDomain(),
                request.telemetryHostname(), request.telemetryPort());
        keyMaterial.prepare();
        vehicleService.onSettingsChanged();
        return status();
    }

    /** Registers the domain with Tesla (needs the public key to be reachable there). */
    @PostMapping("/register")
    public TeslaFleetStatusResponse register() {
        authService.registerDomain();
        return status();
    }

    /** Starts the sign-in; the browser then opens the returned URL. */
    @PostMapping("/oauth/start")
    public Map<String, String> startOauth() {
        return Map.of("url", authService.authorizationUrl());
    }

    /** Tesla redirects the browser here after the sign-in; back to the admin page with the result. */
    @GetMapping("/oauth/callback")
    public ResponseEntity<Void> oauthCallback(@RequestParam(required = false) String code,
                                              @RequestParam(required = false) String state,
                                              @RequestParam(required = false) String error) {
        String result;
        if (error != null) {
            log.warn("Tesla sign-in refused: {}", error);
            result = "error";
        } else {
            try {
                authService.completeAuthorization(code, state);
                vehicleService.onSettingsChanged();
                result = "connected";
            } catch (RuntimeException ex) {
                log.warn("Tesla sign-in failed: {}", ex.getMessage());
                result = "error";
            }
        }
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create("/admin/tesla?fleet=" + result))
                .build();
    }

    @PostMapping("/disconnect")
    public TeslaFleetStatusResponse disconnect() {
        authService.disconnect();
        vehicleService.onSettingsChanged();
        return status();
    }

    /** Tells the car to stream telemetry to our server. */
    @PostMapping("/telemetry")
    public TeslaFleetStatusResponse configureTelemetry() {
        telemetryService.configure();
        return status();
    }

    /** What the car reports about its telemetry configuration (one billed request). */
    @GetMapping("/telemetry")
    public JsonNode telemetryStatus() {
        return telemetryService.remoteStatus();
    }

    private LocalDateTime local(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, clock.getZone());
    }
}
