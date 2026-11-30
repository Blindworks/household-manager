package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.household.manager.tesla.state.TeslaVehicleStateKind;

import java.time.LocalDateTime;
import java.util.List;

/**
 * GET /v1/tesla/states — state history of the last {@code hours} hours from the stored reads.
 * Times are local household time.
 *
 * @param maxGapMinutes a read counts for at most this long; longer stretches without a read are
 *                      {@code UNKNOWN}
 * @param totals        time per state that occurs in the window; the minutes add up to the window
 * @param segments      the state timeline, oldest first, without gaps or overlaps
 * @param points        the key values of the reads, oldest first, averaged into at most
 *                      {@code 500} points for long windows
 */
public record TeslaStatesResponse(int hours, LocalDateTime from, LocalDateTime to, long maxGapMinutes,
                                  List<Total> totals, List<Segment> segments, List<Point> points) {

    public record Total(TeslaVehicleStateKind kind, long minutes, int percent) {
    }

    public record Segment(TeslaVehicleStateKind kind, LocalDateTime startedAt, LocalDateTime endedAt, long minutes,
                          int reads) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Point(LocalDateTime at, TeslaVehicleStateKind state, Integer batteryLevel, Double rangeKm,
                        Double insideTemp, Double outsideTemp, Double odometerKm, Double chargerPowerKw,
                        Double speedKmh) {
    }
}
