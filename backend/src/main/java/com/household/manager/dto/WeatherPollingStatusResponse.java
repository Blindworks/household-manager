package com.household.manager.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Status der Wetter-Polling-Aufgabe. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WeatherPollingStatusResponse {

    private String stationId;
    private String schedule;

    private LocalDateTime lastPollTime;

    private String lastError;
}
