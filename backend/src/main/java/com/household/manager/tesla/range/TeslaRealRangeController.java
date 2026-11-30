package com.household.manager.tesla.range;

import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.dto.TeslaRealRangeResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Real-world range. Reading is KIOSK via the generic GET rule; answers come from the own history only. */
@RestController
@RequiredArgsConstructor
public class TeslaRealRangeController {

    private final TeslaVehicleService vehicleService;
    private final TeslaRealRangeService realRangeService;

    /** @param basisKm newest drives up to this distance; missing = all recorded drives */
    @GetMapping("/v1/tesla/real-range")
    public TeslaRealRangeResponse realRange(@RequestParam(name = "basisKm", required = false) Double basisKm) {
        return realRangeService.realRange(vehicleService.currentVehicle(), basisKm);
    }
}
