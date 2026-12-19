package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * GET /v1/tesla/charging-costs. Costs in €, energy in kWh (grid = from the grid or billed by the charger, incl. AC/DC charging loss), distance in km.
 * The comparison car ({@code comparisonCar}) drives with {@code fuelConsumptionLPer100Km} ({@code consumptionDefault}
 * = not set, default value); {@code fuelPricePerLiter} is the current price, E10_LIVE (median near home at
 * {@code fuelPriceAt} over {@code fuelStations} stations) or MANUAL (Admin → Tesla). Each drive uses the E10
 * average of its day when one was recorded. {@code combustionCost}/{@code savings} are missing without a price;
 * {@code priceMissing} says that sessions without a price added no cost. Periods oldest first, places by grid
 * energy, largest first. {@code dataSince} is the first recorded charge or drive.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaChargingCostsResponse(String group, LocalDate from, LocalDateTime dataSince,
                                         String comparisonCar, Double fuelPricePerLiter,
                                         Double fuelConsumptionLPer100Km, boolean consumptionDefault,
                                         String fuelPriceSource, LocalDateTime fuelPriceAt, Integer fuelStations,
                                         double acLossPercent, double dcLossPercent, Sum total, List<Period> periods, List<Place> places) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Sum(int sessions, double energyAddedKwh, double gridKwh, double cost, boolean priceMissing,
                      double distanceKm, Double combustionCost, Double savings, Double pricePerKwh,
                      Double costPer100Km) {
    }

    public record Period(LocalDate start, Sum sum) {
    }

    /**
     * {@code stationId} = a charging favorite, {@code placeId} = a saved Tesla place, both missing = grouped by
     * {@code kind} (HOME, SUPERCHARGER or OTHER).
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Place(String key, String stationId, Long placeId, String name, String kind, Double chargerPowerKw, int sessions,
                        double gridKwh, Double cost, boolean priceMissing, Double pricePerKwh, double sharePercent) {
    }
}
