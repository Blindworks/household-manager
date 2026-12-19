package com.household.manager.tesla;

import java.time.Duration;

/**
 * Faster polling while the car is busy (admin page). Applies only while the last successful read
 * showed the car driving, charging, or finished charging and still plugged in (so unplugging is
 * noticed soon and the hub card "Tesla fertig geladen" disappears); a parked or sleeping car keeps
 * the regular interval, so polling never wakes it.
 *
 * @param drivingMinutes  interval while the last read was in gear D/R/N
 * @param chargingMinutes interval while the last read was charging or finished and still plugged in
 */
public record TeslaActivePolling(int drivingMinutes, int chargingMinutes) {

    /** The shorter of {@code regular} and the interval for the car's last known activity. */
    public Duration intervalFor(TeslaVehicleSnapshot vehicle, Duration regular) {
        if (vehicle == null) {
            return regular;
        }
        Duration active;
        if (vehicle.isDriving()) {
            active = Duration.ofMinutes(drivingMinutes);
        } else if (vehicle.isCharging() || finishedAndPluggedIn(vehicle)) {
            active = Duration.ofMinutes(chargingMinutes);
        } else {
            return regular;
        }
        return active.compareTo(regular) < 0 ? active : regular;
    }

    private static boolean finishedAndPluggedIn(TeslaVehicleSnapshot vehicle) {
        return "Complete".equalsIgnoreCase(vehicle.chargingState()) && !Boolean.FALSE.equals(vehicle.pluggedIn());
    }
}
