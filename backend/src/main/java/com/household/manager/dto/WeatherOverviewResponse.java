package com.household.manager.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/** Gesamtantwort der Wetterseite: aktuell + Vorhersage + Warnungen + nextRain. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WeatherOverviewResponse {

    private String stationId;
    private WeatherConditions current;
    private List<WeatherForecastHour> hourlyForecast;
    private List<WeatherForecastDay> dailyForecast;
    private List<WeatherWarning> warnings;

    private LocalDateTime nextRain;
}
