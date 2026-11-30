package com.household.manager.tesla.nearby;

/**
 * One charging site near the car as Tesla reports it ({@code nearby_charging_sites}).
 * Stall counts exist only for Superchargers; {@code null} means Tesla did not report it.
 */
public record TeslaChargingSite(
        Kind kind,
        String name,
        double latitude,
        double longitude,
        Double distanceKm,
        Integer availableStalls,
        Integer totalStalls,
        boolean closed) {

    public enum Kind {
        SUPERCHARGER,
        DESTINATION
    }
}
