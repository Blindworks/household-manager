package com.household.manager.tesla.fleet.dto;

import com.household.manager.tesla.fleet.TeslaFleetRegion;

import java.time.LocalDateTime;

/**
 * State of the direct Tesla connection for the admin page. Secrets and tokens never leave the
 * backend; only whether they exist.
 *
 * @param redirectUri          to be entered in the Tesla developer app
 * @param publicKeyUrl         where Tesla fetches the public key (must be reachable without login)
 * @param pairingUrl           opens the Tesla app to add the key to the car
 * @param telemetryCertHost    host name of the current telemetry server certificate; differs from
 *                             {@code telemetryHostname} until saved again
 * @param telemetryRestartHint true when the telemetry host changed after the last configuration,
 *                             i.e. the fleet-telemetry container must be restarted
 */
public record TeslaFleetStatusResponse(
        String clientId,
        boolean clientSecretConfigured,
        TeslaFleetRegion region,
        String appDomain,
        String telemetryHostname,
        int telemetryPort,
        String redirectUri,
        String publicKeyUrl,
        String pairingUrl,
        boolean keyMaterialReady,
        String keyMaterialError,
        String registeredDomain,
        LocalDateTime registeredAt,
        boolean connected,
        String telemetryCertHost,
        String telemetryVin,
        String telemetryTarget,
        LocalDateTime telemetryExpiresAt,
        boolean telemetryRestartHint,
        LocalDateTime lastTelemetryAt) {
}
