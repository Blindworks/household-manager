package com.household.manager.tesla.state;

import com.household.manager.tesla.TeslaVehicleSnapshot;

/**
 * State of the car at one read. {@code ASLEEP} also covers an offline car with the Fleet API (it
 * answers both with HTTP 408); only Tessie reports {@code OFFLINE} on its own. {@code UNKNOWN} never
 * is stored: it marks stretches without any read (failed polls, backend down, before recording).
 */
public enum TeslaVehicleStateKind {
    DRIVING,
    CHARGING,
    ONLINE,
    ASLEEP,
    OFFLINE,
    UNKNOWN;

    /** The only rule from a successful read to a state: driving wins over charging, both over online. */
    public static TeslaVehicleStateKind of(TeslaVehicleSnapshot vehicle) {
        String state = vehicle.vehicleState();
        if ("asleep".equalsIgnoreCase(state)) {
            return ASLEEP;
        }
        if ("offline".equalsIgnoreCase(state)) {
            return OFFLINE;
        }
        if (vehicle.isDriving()) {
            return DRIVING;
        }
        if (vehicle.isCharging()) {
            return CHARGING;
        }
        return ONLINE;
    }
}
