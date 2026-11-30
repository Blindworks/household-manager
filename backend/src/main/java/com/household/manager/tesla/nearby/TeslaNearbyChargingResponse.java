package com.household.manager.tesla.nearby;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Charging sites near the car, nearest first. {@code fetchedAt} is household time;
 * {@code cached} is true when the answer of a request less than a minute ago was reused.
 */
public record TeslaNearbyChargingResponse(LocalDateTime fetchedAt, boolean cached, List<TeslaChargingSite> sites) {
}
