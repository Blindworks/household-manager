package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;
import java.util.List;

/**
 * GET /v1/tesla/charges — charging sessions of the period, newest first. Times are local household
 * time and poll times (the real start lies up to one poll interval earlier). {@code current} is the
 * session running right now (id 0, {@code endedAt} = last charging poll), not counted in the totals.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaChargesResponse(int days, int count, double totalEnergyKwh, Double totalGridKwh,
                                   List<Charge> charges, Charge current) {

    /** Without prices (and grid energy) yet; {@link com.household.manager.tesla.cost.TeslaChargeStationService} adds them. */
    public TeslaChargesResponse(int days, int count, double totalEnergyKwh, List<Charge> charges) {
        this(days, count, totalEnergyKwh, null, charges, null);
    }

    /** Copy with the session running right now ({@code null} when the car is not charging). */
    public TeslaChargesResponse withCurrent(Charge running) {
        return new TeslaChargesResponse(days, count, totalEnergyKwh, totalGridKwh, charges, running);
    }

    /**
     * @param batteryAdded       percentage points added
     * @param durationMinutes    {@code endedAt − startedAt}
     * @param fastCharger        DC fast charger; missing when the car never reported it
     * @param kmSinceLastCharge  odometer difference to the previous recorded session
     * @param stationId          charging favorite (/charging) within 150 m of the session, if any
     * @param station            name of that favorite
     * @param stationOperator    its operator (stored by hand or from the charging source)
     * @param stationAddress     its address
     * @param priceSource        where the price comes from: STATION (favorite price) or the kind
     *                           (HOME, SUPERCHARGER, OTHER) with the price from Admin → Tesla
     * @param pricePerKwh        price used for the cost; missing = no price known
     * @param gridKwh            energy from the grid or billed by the charger: energy added plus the AC or DC
     *                           charging loss from Admin → Tesla (the car only reports what reached the battery)
     * @param cost               cost of the session (grid energy × price); missing without price
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Charge(
            long id,
            LocalDateTime startedAt,
            LocalDateTime endedAt,
            long durationMinutes,
            Double latitude,
            Double longitude,
            Boolean atHome,
            Integer startBattery,
            Integer endBattery,
            Integer batteryAdded,
            Double startRangeKm,
            Double endRangeKm,
            Integer chargeLimit,
            Double energyAddedKwh,
            Double rangeAddedKm,
            Double maxPowerKw,
            Boolean fastCharger,
            Double outsideTemp,
            Double odometerKm,
            Double kmSinceLastCharge,
            int polls,
            String place,
            String stationId,
            String station,
            String stationOperator,
            String stationAddress,
            String priceSource,
            Double pricePerKwh,
            Double gridKwh,
            Double cost
    ) {

        /** Copy with the saved place of the session ({@code null} outside all places). */
        public Charge named(com.household.manager.tesla.place.TeslaPlaceMatcher places) {
            return new Charge(id, startedAt, endedAt, durationMinutes, latitude, longitude, atHome,
                    startBattery, endBattery, batteryAdded, startRangeKm, endRangeKm, chargeLimit,
                    energyAddedKwh, rangeAddedKm, maxPowerKw, fastCharger, outsideTemp, odometerKm,
                    kmSinceLastCharge, polls, places.nameAt(latitude, longitude), stationId, station, stationOperator,
                    stationAddress, priceSource,
                    pricePerKwh, gridKwh, cost);
        }

        /** Copy with the charging station and price of the session. */
        public Charge priced(String stationId, String station, String stationOperator, String stationAddress,
                             String priceSource, Double pricePerKwh, Double gridKwh, Double cost) {
            return new Charge(id, startedAt, endedAt, durationMinutes, latitude, longitude, atHome,
                    startBattery, endBattery, batteryAdded, startRangeKm, endRangeKm, chargeLimit,
                    energyAddedKwh, rangeAddedKm, maxPowerKw, fastCharger, outsideTemp, odometerKm,
                    kmSinceLastCharge, polls, place, stationId, station, stationOperator, stationAddress, priceSource,
                    pricePerKwh, gridKwh, cost);
        }
    }
}
