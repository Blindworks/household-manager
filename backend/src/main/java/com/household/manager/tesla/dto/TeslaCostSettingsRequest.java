package com.household.manager.tesla.dto;

/**
 * Prices for the cost forecast in €/kWh, fuel price (€/l) and consumption (l/100 km) of the combustion car to
 * compare with; {@code null} clears a value, a {@code null} loss resets it to its default (AC 10 %, DC 12 %).
 */
public record TeslaCostSettingsRequest(Double homePricePerKwh, Double superchargerPricePerKwh, Double otherPricePerKwh,
                                       Double acLossPercent, Double dcLossPercent, Double fuelPricePerLiter,
                                       Double fuelConsumptionLPer100Km) {
}
