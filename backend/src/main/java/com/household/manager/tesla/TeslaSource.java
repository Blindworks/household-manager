package com.household.manager.tesla;

/** Where the vehicle data comes from (admin setting). */
public enum TeslaSource {
    /** Tessie (paid service with its own REST API). */
    TESSIE,
    /** Tesla Fleet API directly, commands through the signing proxy, live data via Fleet Telemetry. */
    FLEET
}
