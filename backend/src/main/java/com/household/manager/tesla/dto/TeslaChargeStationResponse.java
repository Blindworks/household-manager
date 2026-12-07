package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * GET /v1/tesla/charges/{id}/station and PUT …/price — the charging station of a recorded charge.
 *
 * @param found       a station lies within 150 m of the charge
 * @param favorite    the station is a charging favorite (/charging); only favorites carry a price
 * @param pricePerKwh direct price of the favorite; missing = none
 * @param kind        kind of the charge (HOME, SUPERCHARGER, OTHER); its price from Admin → Tesla applies
 *                    when the station has no own price
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaChargeStationResponse(long chargeId, boolean found, String stationId, String name,
                                         String operator, String address, Long distanceMeters, boolean favorite,
                                         Double pricePerKwh, String priceNote, String kind) {
}
