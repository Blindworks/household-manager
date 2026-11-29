package com.household.manager.tesla;

import com.household.manager.tesla.tires.TeslaTirePressure;
import lombok.Builder;

import java.time.Instant;

/**
 * Zustand eines Fahrzeugs aus der Tessie- bzw. Fleet-API-Antwort (ergänzt um Fleet-Telemetrie), in Haushaltseinheiten (km, °C, kW).
 * Felder, die Tessie nicht liefert, sind {@code null}, nie 0.
 *
 * @param chargingState     Tesla-Ladezustand wie geliefert ({@code Charging}, {@code Complete},
 *                          {@code Disconnected}, {@code Stopped}, {@code Starting}, {@code NoPower})
 * @param scheduledChargeAt Beginn des geplanten Ladens, nur wenn eines ansteht
 * @param latitude          letzte bekannte Position (für „Zuhause“)
 * @param optionCodes       Tesla-Ausstattungscodes wie geliefert (z. B. {@code "MDL3,PPSW,W40B"}), für das Fahrzeugbild
 * @param measuredAt        Zeitpunkt des Ladezustands in der Tessie-Antwort
 * @param charge            charging details (current, voltage, schedule), {@code null} if unknown
 * @param tirePressure      tire pressures in bar, {@code null} when the answer had none
 */
@Builder(toBuilder = true)
public record TeslaVehicleSnapshot(
        String vin,
        String displayName,
        String vehicleState,
        Integer batteryLevel,
        Double rangeKm,
        Integer chargeLimit,
        String chargingState,
        Boolean pluggedIn,
        Double chargerPowerKw,
        Integer minutesToFullCharge,
        Boolean scheduledChargingPending,
        Instant scheduledChargeAt,
        Boolean chargePortOpen,
        Boolean locked,
        Boolean climateOn,
        Boolean defrostOn,
        Double insideTemp,
        Double outsideTemp,
        Double latitude,
        Double longitude,
        String shiftState,
        String carType,
        String exteriorColor,
        String wheelType,
        String optionCodes,
        Instant measuredAt,
        TeslaChargeDetails charge,
        TeslaTirePressure tirePressure
) {

    public boolean isCharging() {
        return "Charging".equalsIgnoreCase(chargingState) || "Starting".equalsIgnoreCase(chargingState);
    }
}
