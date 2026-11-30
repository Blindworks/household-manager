package com.household.manager.tesla.state;

import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.dto.TeslaStatesResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** State history. Reading is KIOSK via the generic GET rule; answers come from the own history only. */
@RestController
@RequiredArgsConstructor
public class TeslaStateController {

    private final TeslaVehicleService vehicleService;
    private final TeslaStateHistoryService historyService;

    @GetMapping("/v1/tesla/states")
    public TeslaStatesResponse states(
            @RequestParam(defaultValue = "" + TeslaStateHistoryService.DEFAULT_HOURS) int hours) {
        TeslaVehicleSnapshot vehicle = vehicleService.currentVehicle();
        return historyService.history(vehicle == null ? null : vehicle.vin(), hours, vehicleService.pollInterval());
    }
}
