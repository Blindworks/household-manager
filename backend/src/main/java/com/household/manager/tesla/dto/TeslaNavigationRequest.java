package com.household.manager.tesla.dto;

/**
 * Destination to send to the car: exactly one of a free-text {@code address}, the id of a saved
 * place, or coordinates ({@code latitude}/{@code longitude}, labelled with {@code name}, e.g. a
 * nearby charging site).
 */
public record TeslaNavigationRequest(String address, Long placeId, Double latitude, Double longitude, String name) {
}
