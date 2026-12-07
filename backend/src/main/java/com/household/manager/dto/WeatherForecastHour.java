package com.household.manager.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Ein Stundenpunkt der Vorhersage. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WeatherForecastHour {

    private LocalDateTime time;

    private BigDecimal temperature;   // °C
    private BigDecimal precipitation; // mm
    private Integer icon;             // DWD-Icon-Code
}
