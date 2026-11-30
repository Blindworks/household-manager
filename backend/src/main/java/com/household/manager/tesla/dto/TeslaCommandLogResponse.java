package com.household.manager.tesla.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * GET /v1/tesla/commands — commands sent to the car, newest first.
 *
 * @param total      all commands in the window (the list may be cut at the limit)
 * @param failed     failed commands in the window
 * @param entries    at most the requested limit
 */
public record TeslaCommandLogResponse(int days, long total, long failed, List<Entry> entries) {

    /**
     * @param origin      {@code USER}, {@code FLOW}, {@code TELEGRAM}, {@code AGENT}, {@code SERVICE} or {@code SYSTEM}
     * @param originLabel user name, flow name, … for display
     */
    public record Entry(long id, LocalDateTime executedAt, String vin, String source, String command,
                        String label, String params, String origin, String originLabel,
                        boolean success, String errorMessage, Integer durationMs) {
    }
}
