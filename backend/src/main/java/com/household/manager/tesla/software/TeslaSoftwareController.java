package com.household.manager.tesla.software;

import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.dto.TeslaSoftwareResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Software version history. Reading is KIOSK via the generic GET rule; no Tesla request. */
@RestController
@RequiredArgsConstructor
public class TeslaSoftwareController {

    private final TeslaVehicleService vehicleService;
    private final TeslaSoftwareService softwareService;

    @GetMapping("/v1/tesla/software")
    public TeslaSoftwareResponse software() {
        return softwareService.history(vehicleService.currentVehicle());
    }
}
