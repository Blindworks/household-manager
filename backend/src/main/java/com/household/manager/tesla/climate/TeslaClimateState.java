package com.household.manager.tesla.climate;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Climate settings of the car from {@code climate_state} and {@code vehicle_config}.
 * Missing values are {@code null}, never 0; the view only shows what the car reports.
 *
 * @param seatHeaterFrontLeft     0 (off) to 3, also for the other seats
 * @param seatCoolerFrontLeft     0 (off) to 3, only on cars with ventilated seats
 * @param climateKeeperMode       {@link TeslaClimateMode.Keeper} name
 * @param cabinOverheatProtection {@link TeslaClimateMode.OverheatProtection} name
 * @param copTemperature          {@link TeslaClimateMode.CopTemperature} name
 * @param hasRearSeatHeaters      equipment flag; {@code null} when the car does not say
 * @param hasSeatCooling          equipment flag; {@code null} when the car does not say
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaClimateState(
        Double driverTemp,
        Double passengerTemp,
        Double minTemp,
        Double maxTemp,
        Integer seatHeaterFrontLeft,
        Integer seatHeaterFrontRight,
        Integer seatHeaterRearLeft,
        Integer seatHeaterRearCenter,
        Integer seatHeaterRearRight,
        Integer seatCoolerFrontLeft,
        Integer seatCoolerFrontRight,
        Boolean steeringWheelHeater,
        String climateKeeperMode,
        String cabinOverheatProtection,
        String copTemperature,
        Boolean bioweaponMode,
        Boolean hasRearSeatHeaters,
        Boolean hasSeatCooling
) {
}
