package com.household.manager.tablet;

/**
 * Night rest right now, read by the tablet app and the dashboard.
 *
 * @param active            motion must not wake the display, a touch wakes it dimmed
 * @param paused            it is night, but somebody lifted the night rest until its end
 * @param endsAt            end of the night, {@code HH:mm}
 * @param brightnessPercent display brightness while active
 */
public record TabletNightStatus(boolean active, boolean paused, String endsAt, int brightnessPercent) {
}
