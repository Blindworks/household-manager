package com.household.manager.tesla;

/** A vehicle of the connected account (choice on the admin page), from Tessie or the Fleet API. */
public record TeslaVehicleSummary(String vin, String displayName) {
}
