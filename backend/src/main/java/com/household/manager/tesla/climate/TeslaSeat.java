package com.household.manager.tesla.climate;

/** Seats with a heater (and, in front, possibly a cooler). */
public enum TeslaSeat {
    FRONT_LEFT,
    FRONT_RIGHT,
    REAR_LEFT,
    REAR_CENTER,
    REAR_RIGHT;

    public boolean isFront() {
        return this == FRONT_LEFT || this == FRONT_RIGHT;
    }
}
