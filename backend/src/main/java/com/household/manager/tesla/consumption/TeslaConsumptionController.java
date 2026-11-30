package com.household.manager.tesla.consumption;

import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.dto.TeslaConsumptionResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Consumption statistics. Reading is KIOSK via the generic GET rule; answers come from the own history only. */
@RestController
@RequiredArgsConstructor
public class TeslaConsumptionController {

    private final TeslaVehicleService vehicleService;
    private final TeslaConsumptionService consumptionService;

    /**
     * @param days  window up to today, 1–365
     * @param group DAY, WEEK or MONTH
     */
    @GetMapping("/v1/tesla/consumption")
    public TeslaConsumptionResponse consumption(
            @RequestParam(defaultValue = "" + TeslaConsumptionService.DEFAULT_DAYS) int days,
            @RequestParam(defaultValue = "DAY") String group) {
        return consumptionService.consumption(vehicleService.currentVehicle(), days, group);
    }
}
