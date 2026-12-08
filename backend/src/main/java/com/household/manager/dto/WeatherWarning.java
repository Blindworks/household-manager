package com.household.manager.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Eine amtliche DWD-Wetterwarnung. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WeatherWarning {

    /** DWD sends an identifier like "2.49.0.0.276.0.DWD.PVW.…", older payloads a number. */
    private String warnId;
    private String event;
    private Integer level;
    private String headline;
    private String description;
    private String instruction;

    private LocalDateTime start;

    private LocalDateTime end;
}
