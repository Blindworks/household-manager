package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Battery health from the recorded charging sessions; unknown values are left out.
 *
 * @param sessions         recorded charging sessions
 * @param samples          sessions that yielded a capacity or max range estimate
 * @param energyChargedKwh energy added in all recorded sessions
 * @param basis            {@code RANGE} or {@code CAPACITY}: what {@code healthPercent} is based on
 * @param cycles           equivalent full cycles since recording started
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaBatteryResponse(int sessions, int samples, double energyChargedKwh, Double capacityKwh,
                                   Double originalCapacityKwh, Double maxRangeKm, Double originalMaxRangeKm,
                                   Double healthPercent, Double degradationPercent, String basis, Double cycles,
                                   List<Point> points) {

    /** One session's estimate (household time); either value may be missing. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Point(LocalDateTime at, Double odometerKm, Double capacityKwh, Double maxRangeKm) {
    }
}
