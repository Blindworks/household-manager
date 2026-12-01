package com.household.manager.tesla.fleet;

import com.fasterxml.jackson.databind.JsonNode;
import com.household.manager.tesla.TeslaCommand;
import com.household.manager.tesla.TeslaDestination;
import com.household.manager.tesla.TeslaException;
import com.household.manager.tesla.TeslaRawStateStore;
import com.household.manager.tesla.TeslaSource;
import com.household.manager.tesla.TeslaVehicleAsleepException;
import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.TeslaVehicleSource;
import com.household.manager.tesla.TeslaVehicleSummary;
import com.household.manager.tesla.TessieStateParser;
import com.household.manager.tesla.climate.TeslaClimateCommand;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Tesla Fleet API as vehicle source. Reading never wakes the car (a sleeping car answers
 * 408 and keeps its last state); commands wake it once if needed and retry.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class FleetVehicleSource implements TeslaVehicleSource {

    static final long WAKE_POLL_MS = 2000;

    private final TeslaFleetSettingsService settingsService;
    private final TeslaFleetAuthService authService;
    private final FleetApiClient client;
    private final TeslaFleetProperties properties;
    private final Clock clock;
    private final TeslaRawStateStore rawStateStore;
    /** Last known position for closing windows; a provider because the service depends on all sources. */
    private final ObjectProvider<TeslaVehicleService> vehicleService;

    @Override
    public TeslaSource kind() {
        return TeslaSource.FLEET;
    }

    @Override
    public boolean isConfigured() {
        return settingsService.current().hasCredentials() && authService.isConnected();
    }

    @Override
    public List<TeslaVehicleSummary> listVehicles() {
        return client.listVehicles(region(), authService.accessToken());
    }

    @Override
    public TeslaVehicleSnapshot fetchState(String vin) {
        JsonNode response = client.vehicleData(region(), authService.accessToken(), vin);
        TeslaVehicleSnapshot snapshot = TessieStateParser.parse(response, vin);
        rawStateStore.record(snapshot.vin(), response);
        return snapshot;
    }

    @Override
    public void sendCommand(String vin, TeslaCommand command, Integer value) {
        FleetCommands.FleetCommand fleetCommand = command == TeslaCommand.CLOSE_WINDOWS
                ? closeWindows() : FleetCommands.of(command, value);
        send(vin, fleetCommand, command.getLabel());
    }

    @Override
    public void sendClimateCommand(String vin, TeslaClimateCommand command) {
        send(vin, FleetClimateCommands.of(command), command.action().getLabel());
    }

    @Override
    public void sendDestination(String vin, TeslaDestination destination) {
        send(vin, FleetCommands.navigation(destination, clock.millis()), "Ziel senden");
    }

    /**
     * Charging sites near the car (Tesla {@code nearby_charging_sites}, raw answer). Only called on
     * a user action, never by a poll. Wakes the car once if it sleeps, like the Tesla app does.
     */
    public JsonNode nearbyChargingSites(String vin) {
        try {
            return client.nearbyChargingSites(region(), authService.accessToken(), vin);
        } catch (TeslaVehicleAsleepException ex) {
            wake(vin);
            return client.nearbyChargingSites(region(), authService.accessToken(), vin);
        }
    }

    /** Sends a command, wakes the car once if it sleeps and fails when the car refuses it. */
    private void send(String vin, FleetCommands.FleetCommand fleetCommand, String label) {
        JsonNode response;
        try {
            response = dispatch(vin, fleetCommand);
        } catch (TeslaVehicleAsleepException ex) {
            wake(vin);
            response = dispatch(vin, fleetCommand);
        }
        if (!response.path("result").asBoolean(false)) {
            String reason = response.path("reason").asText("");
            throw new TeslaException("Das Auto hat „" + label + "“ nicht ausgeführt"
                    + (reason.isBlank() ? "." : ": " + reason));
        }
    }

    /** Signed commands go through the proxy, unsigned sharing commands straight to the Fleet API. */
    private JsonNode dispatch(String vin, FleetCommands.FleetCommand fleetCommand) {
        return fleetCommand.unsigned()
                ? client.restCommand(region(), authService.accessToken(), vin, fleetCommand.name(), fleetCommand.body())
                : client.command(authService.accessToken(), vin, fleetCommand.name(), fleetCommand.body());
    }

    private FleetCommands.FleetCommand closeWindows() {
        TeslaVehicleService service = vehicleService.getIfAvailable();
        TeslaVehicleSnapshot vehicle = service == null ? null : service.currentVehicle();
        return FleetCommands.of(TeslaCommand.CLOSE_WINDOWS,
                vehicle == null ? null : vehicle.latitude(), vehicle == null ? null : vehicle.longitude());
    }

    @Override
    public void wakeUp(String vin) {
        wake(vin);
    }

    /** Wakes the car and waits until it reports {@code online} (at most {@code wake-timeout-ms}). */
    void wake(String vin) {
        log.info("Waking Tesla {}", vin);
        TeslaFleetRegion region = region();
        client.wakeUp(region, authService.accessToken(), vin);
        Instant deadline = clock.instant().plusMillis(properties.getWakeTimeoutMs());
        while (clock.instant().isBefore(deadline)) {
            sleep();
            if ("online".equalsIgnoreCase(client.vehicleState(region, authService.accessToken(), vin))) {
                return;
            }
        }
        throw new TeslaException("Das Auto ist nicht rechtzeitig aufgewacht.");
    }

    void sleep() {
        try {
            Thread.sleep(WAKE_POLL_MS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new TeslaException("Aufwecken unterbrochen", ex);
        }
    }

    private TeslaFleetRegion region() {
        return settingsService.current().region();
    }
}
