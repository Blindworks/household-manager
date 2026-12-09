package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * GET /v1/tesla/drives/{id}/addresses — street addresses at start and end of a drive (OpenStreetMap via
 * Photon), each missing when unknown or when the lookup failed.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaDriveAddressesResponse(String startAddress, String endAddress) {
}
