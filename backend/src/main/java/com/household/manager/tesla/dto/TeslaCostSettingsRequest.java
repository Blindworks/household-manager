package com.household.manager.tesla.dto;

/**
 * Prices for the cost forecast in €/kWh, fuel price (€/l) and consumption (l/100 km) of the combustion car to
 * compare with; {@code null} clears a value, a {@code null} loss resets it to 10 %.
 */
public record TeslaCostSettingsRequest(Double homePricePerKwh, Double superchargerPricePerKwh, Double otherPricePerKwh,
                                       Double acLossPercent, Double fuelPricePerLiter,
                                       Double fuelConsumptionLPer100Km) {
}
