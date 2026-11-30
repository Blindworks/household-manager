package com.household.manager.tesla.dto;

/** Original battery values; {@code null} clears a value. */
public record TeslaBatterySettingsRequest(Double originalCapacityKwh, Double originalMaxRangeKm) {
}
