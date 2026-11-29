package com.household.manager.tesla.climate;

/**
 * Values of the mode-type climate settings. Kept as plain constants so the request can carry
 * one {@code mode} string for every action; {@link TeslaClimateCommand#validate()} checks it.
 */
public final class TeslaClimateMode {

    /** Climate keeper: off, keep, dog, camp. */
    public enum Keeper { OFF, ON, DOG, CAMP }

    /** Cabin overheat protection: off, on (with A/C), fan only. */
    public enum OverheatProtection { OFF, ON, FAN_ONLY }

    /** Activation temperature of the cabin overheat protection: 30, 35 or 40 °C. */
    public enum CopTemperature { LOW, MEDIUM, HIGH }

    private TeslaClimateMode() {
    }
}
