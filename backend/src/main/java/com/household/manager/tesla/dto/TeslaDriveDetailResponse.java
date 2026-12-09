package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;
import java.util.List;

/**
 * GET /v1/tesla/drives/{id} — one drive with everything the own history holds about it. Times are poll
 * times (the real drive lies in between), so duration and average speed are approximate.
 *
 * @param energyKwh         estimated energy used, same rule as the consumption card ({@code energyBasis})
 * @param efficiencyPercent distance driven per rated range used × 100 (100 = as rated)
 * @param startAddress      street address at the start (OpenStreetMap), missing when unknown
 * @param samples           regular reads of the car during the drive, oldest first
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaDriveDetailResponse(
        TeslaDrivesResponse.Drive drive,
        long durationMinutes,
        Double averageSpeedKmh,
        Double energyKwh,
        Double whPerKm,
        String energyBasis,
        Double efficiencyPercent,
        Double startRangeKm,
        Double endRangeKm,
        Double insideTempStart,
        Double insideTempEnd,
        Double outsideTempStart,
        Double outsideTempEnd,
        Boolean climateOn,
        String startAddress,
        String endAddress,
        List<Sample> samples
) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Sample(LocalDateTime at, String state, Double speedKmh, Integer batteryLevel, Double rangeKm,
                         Double insideTemp, Double outsideTemp) {
    }
}
