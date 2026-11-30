package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Weather at the car's last known position (Bright Sky, DWD). All times are local household time.
 *
 * @param available {@code false} until the first successful read; {@code message} says why
 * @param stale     the last successful read is older than 90 minutes
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaWeatherResponse(
        boolean enabled,
        boolean available,
        String message,
        LocalDateTime fetchedAt,
        Boolean stale,
        Double latitude,
        Double longitude,
        String place,
        String stationName,
        Double stationDistanceKm,
        Hour current,
        Boolean frost,
        Boolean rain,
        LocalDateTime frostExpectedAt,
        LocalDateTime rainExpectedAt,
        Double minTemperatureNext12h,
        double frostThresholdC,
        List<Hour> hours,
        List<Day> days) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Hour(LocalDateTime time, Double temperature, Double precipitation, Integer precipitationProbability,
                       String condition, String icon, Double windSpeed, Double windGust, Integer cloudCover,
                       Integer humidity) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Day(LocalDate date, Double temperatureMin, Double temperatureMax, Double precipitation,
                      String icon) {
    }
}
