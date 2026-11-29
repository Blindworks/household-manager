package com.household.manager.tesla.fleet;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Fleet API region of the Tesla account; European accounts live in EU. */
@Getter
@RequiredArgsConstructor
public enum TeslaFleetRegion {
    EU("https://fleet-api.prd.eu.vn.cloud.tesla.com"),
    NA("https://fleet-api.prd.na.vn.cloud.tesla.com");

    private final String baseUrl;
}
