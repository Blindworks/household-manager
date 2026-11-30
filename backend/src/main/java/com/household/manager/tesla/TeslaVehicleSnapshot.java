package com.household.manager.tesla;

import com.household.manager.tesla.tires.TeslaTirePressure;
import com.household.manager.tesla.climate.TeslaClimateState;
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
 * @param sentryMode        Sentry mode on ({@code vehicle_state.sentry_mode}); only fresh while the car is awake
 * @param optionCodes       Tesla-Ausstattungscodes wie geliefert (z. B. {@code "MDL3,PPSW,W40B"}), für das Fahrzeugbild
 * @param measuredAt        Zeitpunkt des Ladezustands in der Tessie-Antwort
 * @param charge            charging details (current, voltage, schedule), {@code null} if unknown
 * @param tirePressure      tire pressures in bar, {@code null} when the answer had none
 * @param heading           compass heading in degrees (0 = north, clockwise), {@code null} if unknown
 * @param positionAt        time of the GPS fix ({@code drive_state.gps_as_of}), {@code null} if unknown
 * @param openings          doors, frunk, trunk and windows, {@code null} when the source sends none
 * @param climate           climate settings (target temperatures, seat heaters, keeper mode …)
 * @param odometerKm        odometer in km ({@code vehicle_state.odometer}), {@code null} if unknown
 * @param speedKmh          speed in km/h ({@code drive_state.speed}), {@code null} while parked or unknown
 * @param softwareVersion   installed software without build hash ({@code vehicle_state.car_version}, e.g. {@code 2026.38.4})
 * @param softwareUpdateVersion pending update ({@code vehicle_state.software_update.version}), {@code null} if none
 * @param softwareUpdateStatus  state of the pending update ({@code available}, {@code downloading}, {@code scheduled} …),
 *                          {@code null} if none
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
        Boolean sentryMode,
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
        TeslaTirePressure tirePressure,
        Integer heading,
        Instant positionAt,
        TeslaOpenings openings,
        TeslaClimateState climate,
        Double odometerKm,
        Double speedKmh,
        String softwareVersion,
        String softwareUpdateVersion,
        String softwareUpdateStatus
) {

    /** Snapshot without openings and climate (sources and tests that do not know them). */
    public TeslaVehicleSnapshot(String vin, String displayName, String vehicleState, Integer batteryLevel,
                                Double rangeKm, Integer chargeLimit, String chargingState, Boolean pluggedIn,
                                Double chargerPowerKw, Integer minutesToFullCharge, Boolean scheduledChargingPending,
                                Instant scheduledChargeAt, Boolean chargePortOpen, Boolean locked, Boolean sentryMode, Boolean climateOn,
                                Boolean defrostOn, Double insideTemp, Double outsideTemp, Double latitude,
                                Double longitude, String shiftState, String carType, String exteriorColor,
                                String wheelType, String optionCodes, Instant measuredAt, TeslaChargeDetails charge,
                                TeslaTirePressure tirePressure, Integer heading, Instant positionAt) {
        this(vin, displayName, vehicleState, batteryLevel, rangeKm, chargeLimit, chargingState, pluggedIn,
                chargerPowerKw, minutesToFullCharge, scheduledChargingPending, scheduledChargeAt, chargePortOpen,
                locked, sentryMode, climateOn, defrostOn, insideTemp, outsideTemp, latitude, longitude, shiftState, carType,
                exteriorColor, wheelType, optionCodes, measuredAt, charge, tirePressure, heading, positionAt, null, null, null, null,
                null, null, null);
    }

    public boolean isCharging() {
        return "Charging".equalsIgnoreCase(chargingState) || "Starting".equalsIgnoreCase(chargingState);
    }

    /** In gear D, R or N; {@code P} and an unknown gear (sleeping car) count as parked. */
    public boolean isDriving() {
        return "D".equalsIgnoreCase(shiftState) || "R".equalsIgnoreCase(shiftState)
                || "N".equalsIgnoreCase(shiftState);
    }
}
