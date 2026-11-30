package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Original battery values for the admin page, with their allowed ranges; unset values are left out. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaBatterySettingsResponse(Double originalCapacityKwh, Double originalMaxRangeKm,
                                           double minCapacityKwh, double maxCapacityKwh,
                                           double minMaxRangeKm, double maxMaxRangeKm) {
}
