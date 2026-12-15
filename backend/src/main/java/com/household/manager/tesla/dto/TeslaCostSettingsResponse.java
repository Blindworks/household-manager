package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Prices and fuel comparison for the admin page, with their allowed ranges; unset values are left out. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaCostSettingsResponse(Double homePricePerKwh, Double superchargerPricePerKwh, Double otherPricePerKwh,
                                        double acLossPercent, double dcLossPercent, Double fuelPricePerLiter,
                                        Double fuelConsumptionLPer100Km, double minPrice, double maxPrice,
                                        double minLossPercent, double maxLossPercent, double minFuelPrice,
                                        double maxFuelPrice, double minFuelConsumption, double maxFuelConsumption) {
}
