package com.household.manager.tesla.dto;

/** Prices for the cost forecast in €/kWh; {@code null} clears a price, a {@code null} loss resets it to 10 %. */
public record TeslaCostSettingsRequest(Double homePricePerKwh, Double superchargerPricePerKwh, Double otherPricePerKwh,
                                       Double acLossPercent) {
}
