package com.household.manager.tesla.weather;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Last successful weather read for a car position.
 *
 * @param stations DWD station names and distances (km) by Bright Sky source id
 */
public record TeslaWeatherSnapshot(
        Instant fetchedAt,
        double latitude,
        double longitude,
        List<TeslaWeatherHour> hours,
        Map<Integer, Station> stations) {

    public record Station(String name, Double distanceKm) {
    }
}
