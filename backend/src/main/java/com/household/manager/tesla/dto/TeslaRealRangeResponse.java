package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Real-world range from the recorded drives; unknown values are left out.
 *
 * @param drives            all recorded drives
 * @param drivesUsed        drives in the basis (counted drives, newest up to {@code basisKm})
 * @param distanceKm        distance of the drives used
 * @param basisKm           requested basis, missing = all drives
 * @param efficiencyPercent distance driven per rated range used × 100
 * @param capacitySource    {@code ESTIMATED} (battery health) or {@code ORIGINAL} (Admin → Tesla)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaRealRangeResponse(int drives, int drivesUsed, double distanceKm, Double basisKm,
                                     Double efficiencyPercent, Integer batteryLevel, Double ratedRangeKm,
                                     Double realRangeKm, Double ratedFullRangeKm, Double realFullRangeKm,
                                     Double consumptionWhPerKm, Double capacityKwh, String capacitySource) {
}
