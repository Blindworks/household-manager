package com.household.manager.tesla.nearby;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Charging sites near the car. POST on purpose although it reads: every call is billed by Tesla
 * and may wake the car, so it falls to MEMBER via {@code anyRequest} like the commands instead of
 * the KIOSK GET rule.
 */
@RestController
@RequiredArgsConstructor
public class TeslaNearbyChargingController {

    private final TeslaNearbyChargingService nearbyChargingService;

    @PostMapping("/v1/tesla/vehicle/nearby-charging")
    public TeslaNearbyChargingResponse find() {
        return nearbyChargingService.find();
    }
}
