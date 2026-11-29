package com.household.manager.tesla.dto;

/** Tire warning threshold for the admin page, with its allowed range. */
public record TeslaTireSettingsResponse(double lowPressureBar, double minLowPressureBar, double maxLowPressureBar) {
}
