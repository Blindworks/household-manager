package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;
import java.util.List;

/**
 * GET /v1/tesla/cost-forecast. Costs in €, energy in kWh; unknown values are left out. {@code basisDays} is
 * the part of the window that has recorded data, {@code dataSince} the first recorded charge or drive.
 * {@code homePriceSource} is SETTING (Admin → Tesla) or UTILITY (electricity price of the utility prices).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaCostForecastResponse(int days, double basisDays, LocalDateTime dataSince,
                                        int sessions, double energyAddedKwh, double gridKwh, double cost,
                                        boolean priceMissing, Double perMonth, Double perYear, Double perFiveYears,
                                        double distanceKm, Double costPer100Km,
                                        Double homePricePerKwh, String homePriceSource,
                                        Double superchargerPricePerKwh, Double otherPricePerKwh, double acLossPercent,
                                        double dcLossPercent, Comparison comparison,
                                        List<Bucket> buckets) {

    /**
     * The comparison car over the same basis: fuel cost of the km driven in the window ({@code combustionCost})
     * scaled like the charging cost, and the savings. {@code fuelPriceSource} E10_LIVE (median near home) or
     * MANUAL; cost values are missing without a fuel price.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Comparison(String car, Double litersPer100Km, boolean consumptionDefault, Double fuelPricePerLiter,
                             String fuelPriceSource, LocalDateTime fuelPriceAt, Integer fuelStations,
                             Double combustionCost, Double perMonth, Double perYear, Double perFiveYears,
                             Double savingsPerMonth, Double savingsPerYear, Double savingsPerFiveYears) {
    }

    /** Kind HOME, SUPERCHARGER or OTHER; {@code cost} missing when no session of the kind had a price. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Bucket(String kind, int sessions, double energyAddedKwh, double gridKwh, Double cost,
                         boolean priceMissing) {
    }
}
