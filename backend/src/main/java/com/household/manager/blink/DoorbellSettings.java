package com.household.manager.blink;

/**
 * User-facing options of the doorbell dialog.
 *
 * @param enabled        show the dialog on the wall tablet when somebody rings
 * @param displaySeconds how long it stays open when nobody closes it
 */
public record DoorbellSettings(boolean enabled, int displaySeconds) {

    public static DoorbellSettings defaults() {
        return new DoorbellSettings(true, 60);
    }
}
