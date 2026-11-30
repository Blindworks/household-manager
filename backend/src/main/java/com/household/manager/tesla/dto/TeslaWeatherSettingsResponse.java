package com.household.manager.tesla.dto;

public record TeslaWeatherSettingsResponse(boolean enabled, double frostThresholdC, double minFrostThresholdC,
                                           double maxFrostThresholdC) {
}
