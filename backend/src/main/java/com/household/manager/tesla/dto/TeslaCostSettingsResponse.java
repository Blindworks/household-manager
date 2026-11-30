package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Prices for the admin page, with their allowed ranges; unset prices are left out. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaCostSettingsResponse(Double homePricePerKwh, Double superchargerPricePerKwh, Double otherPricePerKwh,
                                        double acLossPercent, double minPrice, double maxPrice,
                                        double minLossPercent, double maxLossPercent) {
}
