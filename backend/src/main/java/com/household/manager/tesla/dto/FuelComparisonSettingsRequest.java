package com.household.manager.tesla.dto;

/**
 * Comparison car of the Tesla costs. {@code carName} blank = default name; {@code tankerkoenigApiKey}
 * {@code null} = unchanged, blank = removed; {@code radiusKm} {@code null} = default (5 km).
 */
public record FuelComparisonSettingsRequest(String carName, String tankerkoenigApiKey, Double radiusKm) {
}
