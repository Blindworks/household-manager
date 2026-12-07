package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;
import java.util.List;

/**
 * GET /v1/tesla/charges — charging sessions of the period, newest first. Times are local household
 * time and poll times (the real start lies up to one poll interval earlier).
 */
public record TeslaChargesResponse(int days, int count, double totalEnergyKwh, List<Charge> charges) {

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
            Double cost
    ) {

        /** Copy with the saved place of the session ({@code null} outside all places). */
        public Charge named(com.household.manager.tesla.place.TeslaPlaceMatcher places) {
            return new Charge(id, startedAt, endedAt, durationMinutes, latitude, longitude, atHome,
                    startBattery, endBattery, batteryAdded, startRangeKm, endRangeKm, chargeLimit,
                    energyAddedKwh, rangeAddedKm, maxPowerKw, fastCharger, outsideTemp, odometerKm,
                    kmSinceLastCharge, polls, places.nameAt(latitude, longitude), stationId, station, stationOperator,
                    stationAddress, priceSource,
                    pricePerKwh, cost);
        }

        /** Copy with the charging station and price of the session. */
        public Charge priced(String stationId, String station, String stationOperator, String stationAddress,
                             String priceSource, Double pricePerKwh, Double cost) {
            return new Charge(id, startedAt, endedAt, durationMinutes, latitude, longitude, atHome,
                    startBattery, endBattery, batteryAdded, startRangeKm, endRangeKm, chargeLimit,
                    energyAddedKwh, rangeAddedKm, maxPowerKw, fastCharger, outsideTemp, odometerKm,
                    kmSinceLastCharge, polls, place, stationId, station, stationOperator, stationAddress, priceSource,
                    pricePerKwh, cost);
        }
    }
}
