package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;
import java.util.List;

/**
 * GET /v1/tesla/charges/{id} — details of one recorded charging session, derived from the regular reads of
 * the car during it ({@code tesla_state_point}); sessions from before those reads were stored fall back to
 * the stored charge curve. Times are poll times, so every value is approximate.
 *
 * @param averagePowerKw     energy added / duration (includes taper and pauses)
 * @param rangePerHourKm     rated range added per hour of the session
 * @param measuredInputKwh   energy taken from the charger, summed from the reported power over the polls that
 *                           saw the car charging (AC only, only the covered part of the session)
 * @param efficiencyPercent  energy reaching the battery per energy taken from the charger over the same polls
 *                           (AC only); missing when the reads are too sparse
 * @param averageVoltage     mean charger voltage while charging (AC)
 * @param averageCurrent     mean actual current while charging (AC)
 * @param phases             phases in use, derived from power, voltage and current
 * @param samples            reads during the session, oldest first
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaChargeDetailResponse(
        long chargeId,
        Double averagePowerKw,
        Double rangePerHourKm,
        Double measuredInputKwh,
        Double efficiencyPercent,
        Integer averageVoltage,
        Integer averageCurrent,
        Integer phases,
        Double insideTempStart,
        Double insideTempEnd,
        Double outsideTempStart,
        Double outsideTempEnd,
        List<Sample> samples
) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Sample(LocalDateTime at, Integer batteryLevel, Double powerKw, Double energyAddedKwh,
                         Double rangeKm, Integer voltage, Integer current) {
    }
}
