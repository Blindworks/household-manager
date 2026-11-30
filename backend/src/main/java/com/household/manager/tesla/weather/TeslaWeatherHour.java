package com.household.manager.tesla.weather;

import java.time.Instant;

/**
 * One hour of weather at the car from Bright Sky (DWD observations for the past, MOSMIX forecast ahead).
 * Every field may be {@code null} when the source does not report it.
 *
 * @param condition Bright Sky condition ({@code dry}, {@code fog}, {@code rain}, {@code sleet}, {@code snow},
 *                  {@code hail}, {@code thunderstorm})
 * @param icon      Bright Sky icon ({@code clear-day}, {@code partly-cloudy-night}, {@code cloudy}, {@code rain} …)
 * @param windSpeed km/h
 * @param windGust  km/h
 */
public record TeslaWeatherHour(
        Instant time,
        Double temperature,
        Double precipitation,
        Integer precipitationProbability,
        String condition,
        String icon,
        Double windSpeed,
        Double windGust,
        Integer cloudCover,
        Integer humidity,
        Integer sourceId) {
}
