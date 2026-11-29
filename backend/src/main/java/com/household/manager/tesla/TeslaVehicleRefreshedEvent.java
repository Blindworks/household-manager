package com.household.manager.tesla;

/**
 * Published after every successful read of the car (not when it sleeps). Listeners must
 * not block: it is published while {@link TeslaVehicleService} holds its lock.
 *
 * @param atHome {@code null} when the position or the home is unknown
 */
public record TeslaVehicleRefreshedEvent(TeslaVehicleSnapshot vehicle, Boolean atHome) {
}
