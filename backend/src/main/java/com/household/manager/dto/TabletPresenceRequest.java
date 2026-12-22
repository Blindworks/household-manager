package com.household.manager.dto;

/**
 * Presence report of the wall tablet app. The battery fields are optional: app versions before
 * the battery report do not send them, and Android may not know the level.
 */
public record TabletPresenceRequest(boolean present, Integer batteryPercent, Boolean charging) {
}
