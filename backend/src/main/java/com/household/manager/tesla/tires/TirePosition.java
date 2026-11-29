package com.household.manager.tesla.tires;

/** Wheel position as used in Tesla's {@code tpms_*_<code>} fields and in our entity ids. */
public enum TirePosition {
    FL("fl", "vorne links"),
    FR("fr", "vorne rechts"),
    RL("rl", "hinten links"),
    RR("rr", "hinten rechts");

    private final String code;
    private final String label;

    TirePosition(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String code() {
        return code;
    }

    public String label() {
        return label;
    }

    public boolean isFront() {
        return this == FL || this == FR;
    }
}
