package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDate;
import java.util.List;

/**
 * Consumption from the recorded drives; unknown values are left out.
 *
 * @param energyBasis    {@code RATED_RANGE} or {@code BATTERY}, missing without capacity
 * @param capacitySource {@code ESTIMATED} (battery health) or {@code ORIGINAL} (Admin → Tesla)
 * @param drivesUsed     drives with an energy value
 * @param periods        periods with at least one drive, oldest first
 * @param temperatures   5 °C bands by outside temperature, coldest first
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaConsumptionResponse(int days, String group, String energyBasis, Double capacityKwh,
                                       String capacitySource, int drives, int drivesUsed, double distanceKm,
                                       Double energyKwh, Double whPerKm, List<Period> periods,
                                       List<TemperatureBand> temperatures) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Period(LocalDate start, int drives, double distanceKm, Double energyKwh, Double whPerKm,
                         Double outsideTemp) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record TemperatureBand(int fromC, int toC, int drives, double distanceKm, Double whPerKm) {
    }
}
