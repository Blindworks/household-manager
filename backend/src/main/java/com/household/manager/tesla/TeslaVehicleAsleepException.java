package com.household.manager.tesla;

/**
 * The car sleeps and was not woken (reading never wakes it, a wake costs money with the
 * Fleet API). Not an outage: the last known state stays valid.
 */
public class TeslaVehicleAsleepException extends TeslaException {

    public TeslaVehicleAsleepException(String message) {
        super(message);
    }
}
