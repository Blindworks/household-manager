package com.household.manager.tesla;

import java.time.Instant;

/**
 * Published when a read found the car asleep (Fleet API 408). A sleeping car is parked, which
 * lets the drive tracking narrow the start of the next drive. Listeners must not block: it is
 * published while {@link TeslaVehicleService} holds its lock.
 */
public record TeslaVehicleAsleepEvent(String vin, Instant at) {
}
