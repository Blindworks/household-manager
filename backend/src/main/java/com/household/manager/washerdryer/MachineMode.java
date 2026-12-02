package com.household.manager.washerdryer;

import java.util.Locale;

/**
 * What the shared plug of washer and dryer is currently powering. {@code STARTING} is the
 * first minutes of a run before the curve is clear enough to tell washer from dryer.
 */
public enum MachineMode {
    OFF,
    STARTING,
    WASHER,
    DRYER;

    /** Entity state value, e.g. {@code washer}. */
    public String stateValue() {
        return name().toLowerCase(Locale.ROOT);
    }

    public boolean isRunning() {
        return this != OFF;
    }

    /** Parses an entity state value; anything unknown is {@code null} (never guessed). */
    public static MachineMode fromStateValue(String value) {
        if (value == null) {
            return null;
        }
        for (MachineMode mode : values()) {
            if (mode.stateValue().equals(value.trim())) {
                return mode;
            }
        }
        return null;
    }
}
