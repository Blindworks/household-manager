package com.household.manager.washerdryer;

/**
 * Tunable thresholds of the washer/dryer detection, maintained on the admin page.
 *
 * @param enabled         detection on/off
 * @param powerEntityId   power sensor of the plug both machines share
 * @param startWatts      a run starts at or above this power
 * @param dryerWatts      any reading at or above this power is the dryer heater (the washer heater stays below)
 * @param offWatts        below this power the machine counts as quiet
 * @param offMinutes      quiet this long ends the run
 * @param classifyMinutes a run that has not reached {@code dryerWatts} after this long is the washer
 */
public record WasherDryerSettings(
        boolean enabled,
        String powerEntityId,
        double startWatts,
        double dryerWatts,
        double offWatts,
        int offMinutes,
        int classifyMinutes
) {

    /** Plug "Waschmaschine Leistung" of this household. */
    public static final String DEFAULT_POWER_ENTITY_ID = "sensor.meross_2112156531504590863548e1e9817420_power";

    public static WasherDryerSettings defaults() {
        return new WasherDryerSettings(true, DEFAULT_POWER_ENTITY_ID, 20, 2500, 5, 10, 3);
    }
}
