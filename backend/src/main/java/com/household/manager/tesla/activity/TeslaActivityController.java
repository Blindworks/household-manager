package com.household.manager.tesla.activity;

import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.dto.TeslaActivityResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Activity timeline. Reading is KIOSK via the generic GET rule; answers come from the own history only. */
@RestController
@RequiredArgsConstructor
public class TeslaActivityController {

    private final TeslaVehicleService vehicleService;
    private final TeslaActivityService activityService;

    @GetMapping("/v1/tesla/activity")
    public TeslaActivityResponse activity(
            @RequestParam(defaultValue = "" + TeslaActivityService.DEFAULT_HOURS) int hours) {
        TeslaVehicleSnapshot vehicle = vehicleService.currentVehicle();
        return activityService.activity(vehicle == null ? null : vehicle.vin(), hours);
    }
}
