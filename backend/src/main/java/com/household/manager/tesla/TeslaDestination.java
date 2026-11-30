package com.household.manager.tesla;

import java.util.Locale;

/**
 * A navigation destination for the car: either a free-text address or coordinates
 * (a saved place). {@code label} is what the audit log and messages show.
 */
public record TeslaDestination(String address, Double latitude, Double longitude, String label) {

    /** Longest address accepted; Tesla's share intent has no documented limit. */
    public static final int MAX_ADDRESS_LENGTH = 300;

    /**
     * Free-text address, trimmed.
     *
     * @throws IllegalArgumentException when blank or too long (400)
     */
    public static TeslaDestination ofAddress(String address) {
        String trimmed = address == null ? "" : address.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("Bitte eine Adresse oder einen Ort angeben.");
        }
        if (trimmed.length() > MAX_ADDRESS_LENGTH) {
            throw new IllegalArgumentException("Die Adresse ist zu lang (höchstens " + MAX_ADDRESS_LENGTH + " Zeichen).");
        }
        return new TeslaDestination(trimmed, null, null, trimmed);
    }

    /** Coordinates of a saved place, labelled with its name. */
    public static TeslaDestination ofCoordinates(String label, double latitude, double longitude) {
        return new TeslaDestination(null, latitude, longitude, label);
    }

    public boolean hasCoordinates() {
        return latitude != null && longitude != null;
    }

    /** Text form for sources that only accept a string: the address or "lat,lon". */
    public String shareText() {
        return hasCoordinates()
                ? String.format(Locale.ROOT, "%.6f,%.6f", latitude, longitude)
                : address;
    }

    public String auditDetail() {
        return "navigate " + label;
    }
}
