package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.household.manager.tesla.TeslaOpenings;
import com.household.manager.tesla.climate.TeslaClimateState;

import com.household.manager.tesla.TeslaChargeDetails;

import java.time.LocalDateTime;

/**
 * Fahrzeug für die Dashboard-Kachel. Zeiten in Haushaltszeit.
 *
 * @param parkedSince        start of the current parking period, missing while driving or without a position
 * @param parkedSinceMinimum {@code true} when the car was already parked at the first poll after a restart,
 *                           so the real start is earlier ("parked since at least")
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaVehicleView(
        String vin,
        String displayName,
        String vehicleState,
        Integer batteryLevel,
        Double rangeKm,
        Integer chargeLimit,
        String chargingState,
        Boolean charging,
        Boolean pluggedIn,
        Double chargerPowerKw,
        Integer minutesToFullCharge,
        Boolean scheduledChargingPending,
        LocalDateTime scheduledChargeAt,
        Boolean chargePortOpen,
        Boolean locked,
        Boolean sentryMode,
        Boolean climateOn,
        Boolean defrostOn,
        Double insideTemp,
        Double outsideTemp,
        Boolean atHome,
        String shiftState,
        String carType,
        String exteriorColor,
        LocalDateTime measuredAt,
        TeslaChargeDetails charge,
        Double latitude,
        Double longitude,
        Integer heading,
        LocalDateTime positionAt,
        LocalDateTime parkedSince,
        Boolean parkedSinceMinimum,
        TeslaOpenings openings,
        TeslaClimateState climate,
        String place
) {
}
