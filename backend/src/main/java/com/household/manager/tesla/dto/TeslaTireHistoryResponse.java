package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;
import java.util.List;

/** Answer of {@code GET /v1/tesla/vehicle/tires/history}: points oldest first, bar. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaTireHistoryResponse(
        int days,
        Double recommendedFront,
        Double recommendedRear,
        double lowPressureBar,
        List<Point> points
) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Point(LocalDateTime at, Double frontLeft, Double frontRight, Double rearLeft, Double rearRight) {
    }
}
