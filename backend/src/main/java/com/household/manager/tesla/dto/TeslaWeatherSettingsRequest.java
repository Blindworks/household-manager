package com.household.manager.tesla.dto;

/** {@code null} keeps the stored value. */
public record TeslaWeatherSettingsRequest(Boolean enabled, Double frostThresholdC) {
}
