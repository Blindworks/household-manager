package com.household.manager.tesla.idle;

import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.dto.TeslaIdlesResponse;
import com.household.manager.tesla.place.TeslaPlaceService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Recorded parking periods. Reading is KIOSK via the generic GET rule; answers come from the own history only. */
@RestController
@RequiredArgsConstructor
public class TeslaIdleController {

    private final TeslaVehicleService vehicleService;
    private final TeslaIdleService idleService;
    private final TeslaPlaceService placeService;

    @GetMapping("/v1/tesla/idles")
    public TeslaIdlesResponse idles(@RequestParam(defaultValue = "" + TeslaIdleService.DEFAULT_DAYS) int days) {
        TeslaVehicleSnapshot vehicle = vehicleService.currentVehicle();
        return idleService.idles(vehicle == null ? null : vehicle.vin(), days, placeService.matcher());
    }
}
