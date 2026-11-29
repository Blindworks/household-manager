package com.household.manager.tesla;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

/**
 * Charging details of the car (Fleet API / Tessie {@code charge_state}), in household units.
 * Fields the source does not send stay {@code null}, never 0.
 *
 * @param chargeCurrentRequest      requested charging current in A (set via "set charging amps")
 * @param chargeCurrentRequestMax   highest current the car accepts at the current charger, in A
 * @param chargerVoltage            voltage while charging, in V
 * @param chargerActualCurrent      current actually flowing, in A
 * @param chargerPhases             phases in use as reported by the car
 * @param energyAddedKwh            energy added in the current/last session
 * @param rangeAddedKm              rated range added in the current/last session
 * @param fastChargerPresent        DC fast charger connected
 * @param chargeLimitMin            lowest charge limit the car accepts, in %
 * @param chargeLimitMax            highest charge limit the car accepts, in %
 * @param scheduledChargingMode     {@code Off}, {@code StartAt} or {@code DepartBy}
 * @param scheduledChargingMinutes  configured start of scheduled charging, minutes after midnight (car time)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Builder(toBuilder = true)
public record TeslaChargeDetails(
        Integer chargeCurrentRequest,
        Integer chargeCurrentRequestMax,
        Integer chargerVoltage,
        Integer chargerActualCurrent,
        Integer chargerPhases,
        Double energyAddedKwh,
        Double rangeAddedKm,
        Boolean fastChargerPresent,
        Integer chargeLimitMin,
        Integer chargeLimitMax,
        String scheduledChargingMode,
        Integer scheduledChargingMinutes
) {
}
