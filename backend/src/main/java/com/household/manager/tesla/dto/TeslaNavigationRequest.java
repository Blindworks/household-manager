package com.household.manager.tesla.dto;

/** Destination to send to the car: either a free-text {@code address} or the id of a saved place. */
public record TeslaNavigationRequest(String address, Long placeId) {
}
