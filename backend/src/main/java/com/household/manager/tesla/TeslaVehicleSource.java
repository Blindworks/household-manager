package com.household.manager.tesla;

import com.fasterxml.jackson.databind.JsonNode;
import com.household.manager.tesla.climate.TeslaClimateCommand;

import java.util.List;

/**
 * One way of reading and controlling the car. {@link TeslaVehicleService} asks the source
 * chosen on the admin page and does not know which one it talks to.
 */
public interface TeslaVehicleSource {

    TeslaSource kind();

    /** True when credentials are present, so a request makes sense. */
    boolean isConfigured();

    List<TeslaVehicleSummary> listVehicles();

    /**
     * Current state of the car.
     *
     * @throws TeslaVehicleAsleepException when the car sleeps and the source does not wake it
     * @throws TeslaException              when the source cannot be reached
     */
    TeslaVehicleSnapshot fetchState(String vin);

    /**
     * Runs the command in the car (wakes it if needed) and returns once it is confirmed.
     *
     * @param value already validated value for commands that take one ({@link TeslaCommand#takesValue()}), else {@code null}
     */
    void sendCommand(String vin, TeslaCommand command, Integer value);

    /**
     * Changes one climate setting (validated {@link TeslaClimateCommand}); wakes the car if needed.
     * Only the Fleet API supports it.
     */
    default void sendClimateCommand(String vin, TeslaClimateCommand command) {
        throw new IllegalStateException("Klima-Einstellungen gibt es nur mit der Quelle „Tesla direkt“.");
    }

    /** Sends a navigation destination to the car's screen; wakes the car if needed. */
    void sendDestination(String vin, TeslaDestination destination);

    /**
     * Charging sites near the car (Tesla {@code nearby_charging_sites}, raw answer). Needs an awake
     * car; a sleeping car is woken. Only called on a user action, never by a poll.
     */
    JsonNode nearbyChargingSites(String vin);
}
