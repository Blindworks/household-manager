package com.household.manager.tablet;

/**
 * Night rest of the wall tablet, maintained on the admin page.
 *
 * @param enabled           whether motion stops waking the display at night
 * @param from              begin of the night, {@code HH:mm} (inclusive)
 * @param to                end of the night, {@code HH:mm} (exclusive)
 * @param brightnessPercent display brightness after a touch during the night
 */
public record TabletNightSettings(boolean enabled, String from, String to, int brightnessPercent) {

    public static TabletNightSettings defaults() {
        return new TabletNightSettings(true, "20:00", "07:00", 10);
    }
}
