package com.household.manager.tesla.fleet.dto;

import com.household.manager.tesla.fleet.TeslaFleetRegion;

/**
 * @param clientSecret {@code null} = unchanged, empty = remove
 */
public record TeslaFleetSettingsRequest(String clientId, String clientSecret, TeslaFleetRegion region,
                                        String appDomain, String telemetryHostname, Integer telemetryPort) {
}
