package com.household.manager.tesla;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/** Tessie as vehicle source; the token comes from the admin settings. */
@Component
@RequiredArgsConstructor
public class TessieVehicleSource implements TeslaVehicleSource {

    private final TessieApiClient apiClient;
    private final TeslaSettingsService settingsService;

    @Override
    public TeslaSource kind() {
        return TeslaSource.TESSIE;
    }

    @Override
    public boolean isConfigured() {
        return settingsService.current().hasToken();
    }

    @Override
    public List<TeslaVehicleSummary> listVehicles() {
        return apiClient.listVehicles(requireToken());
    }

    /** Vehicle list with a token that is not saved yet (check button on the admin page). */
    public List<TeslaVehicleSummary> listVehicles(String token) {
        return apiClient.listVehicles(token);
    }

    @Override
    public TeslaVehicleSnapshot fetchState(String vin) {
        return apiClient.getState(requireToken(), vin);
    }

    @Override
    public void sendCommand(String vin, TeslaCommand command, Integer value) {
        apiClient.sendCommand(requireToken(), vin, command, value);
    }

    @Override
    public void sendDestination(String vin, TeslaDestination destination) {
        apiClient.share(requireToken(), vin, destination);
    }

    @Override
    public com.fasterxml.jackson.databind.JsonNode nearbyChargingSites(String vin) {
        return apiClient.nearbyChargingSites(requireToken(), vin);
    }

    private String requireToken() {
        String token = settingsService.current().apiToken();
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("Bitte zuerst einen Tessie-Token eintragen.");
        }
        return token;
    }
}
