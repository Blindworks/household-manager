package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Answer of {@code GET /v1/tesla/vehicle/tires}. Pressures in bar; missing values are left out.
 *
 * @param configured  {@code false} = no Tesla set up
 * @param lowTires    positions below {@code lowPressureBar} or with Tesla's own warning ({@code FL}, {@code FR}, …)
 * @param measuredAt  time of the car's TPMS reading (household time)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaTiresResponse(
        boolean configured,
        Double frontLeft,
        Double frontRight,
        Double rearLeft,
        Double rearRight,
        Double recommendedFront,
        Double recommendedRear,
        double lowPressureBar,
        List<String> lowTires,
        LocalDateTime measuredAt
) {
}
