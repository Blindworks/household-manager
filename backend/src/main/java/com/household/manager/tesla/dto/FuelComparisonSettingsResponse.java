package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;

/**
 * Comparison car settings for Admin → Tesla, without the API key. {@code livePrice*} is the latest E10 quote
 * near home (median of the open stations, cheapest, number of stations), missing without one;
 * {@code refreshError} is set when the read right after saving failed or there was nothing to read.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record FuelComparisonSettingsResponse(String carName, boolean tankerkoenigConfigured, double radiusKm,
                                             double minRadiusKm, double maxRadiusKm, int maxCarNameLength,
                                             double defaultConsumptionLPer100Km, Double livePricePerLiter,
                                             Double liveMinPricePerLiter, Integer liveStations,
                                             LocalDateTime livePriceAt, String refreshError) {
}
