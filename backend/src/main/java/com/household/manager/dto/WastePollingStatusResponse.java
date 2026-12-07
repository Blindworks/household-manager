package com.household.manager.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Status des Muellabfuhr-Kalenderabrufs. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WastePollingStatusResponse {

    private String schedule;

    private LocalDateTime lastPollTime;

    private String lastError;

    /** Anzahl bekannter Termine ab heute. */
    private long knownEventCount;
}
