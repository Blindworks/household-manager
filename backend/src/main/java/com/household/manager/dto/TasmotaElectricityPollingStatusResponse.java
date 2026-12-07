package com.household.manager.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Status response for Tasmota electricity polling.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TasmotaElectricityPollingStatusResponse {

    private String url;

    private String schedule;

    private LocalDateTime lastPollTime;

    private String lastError;
}
