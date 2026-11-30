package com.household.manager.tesla.sentry;

import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.dto.TeslaSentryResponse;
import com.household.manager.tesla.place.TeslaPlaceService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Recorded sentry mode periods. Reading is KIOSK via the generic GET rule; answers come from the own history only. */
@RestController
@RequiredArgsConstructor
public class TeslaSentryController {

    private final TeslaVehicleService vehicleService;
    private final TeslaSentryService sentryService;
    private final TeslaPlaceService placeService;

    @GetMapping("/v1/tesla/sentry")
    public TeslaSentryResponse sentry(@RequestParam(defaultValue = "" + TeslaSentryService.DEFAULT_DAYS) int days) {
        TeslaVehicleSnapshot vehicle = vehicleService.currentVehicle();
        return sentryService.sessions(vehicle == null ? null : vehicle.vin(), days, placeService.matcher());
    }
}
