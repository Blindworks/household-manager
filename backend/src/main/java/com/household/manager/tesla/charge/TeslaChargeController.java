package com.household.manager.tesla.charge;

import com.household.manager.exception.ResourceNotFoundException;
import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.cost.TeslaChargeStationService;
import com.household.manager.tesla.dto.TeslaChargeDetailResponse;
import com.household.manager.tesla.dto.TeslaChargesResponse;
import com.household.manager.tesla.place.TeslaPlaceService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Recorded charging sessions. Reading is KIOSK via the generic GET rule; answers come from the own history only. */
@RestController
@RequiredArgsConstructor
public class TeslaChargeController {

    private final TeslaVehicleService vehicleService;
    private final TeslaChargeService chargeService;
    private final TeslaPlaceService placeService;
    private final TeslaChargeStationService stationService;
    private final TeslaChargeDetailService detailService;

    @GetMapping("/v1/tesla/charges")
    public TeslaChargesResponse charges(@RequestParam(defaultValue = "" + TeslaChargeService.DEFAULT_DAYS) int days) {
        TeslaVehicleSnapshot vehicle = vehicleService.currentVehicle();
        return stationService.withPrices(
                chargeService.charges(vehicle == null ? null : vehicle.vin(), days, placeService.matcher()));
    }

    /** Charging curve and derived values of the session running right now (404 when the car is not charging). */
    @GetMapping("/v1/tesla/charges/current")
    public TeslaChargeDetailResponse current() {
        TeslaVehicleSnapshot vehicle = vehicleService.currentVehicle();
        return chargeService.running(vehicle == null ? null : vehicle.vin())
                .map(detailService::detail)
                .orElseThrow(() -> new ResourceNotFoundException("Das Auto lädt gerade nicht."));
    }

    /** Charging curve and derived values of one session (404 for an unknown id). */
    @GetMapping("/v1/tesla/charges/{id}")
    public TeslaChargeDetailResponse charge(@PathVariable long id) {
        return detailService.detail(id);
    }
}
