package com.household.manager.tesla.drive;

import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.dto.TeslaDriveAddressesResponse;
import com.household.manager.tesla.dto.TeslaDriveDetailResponse;
import com.household.manager.tesla.dto.TeslaDrivesResponse;
import com.household.manager.tesla.place.TeslaPlaceService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Recorded drives. Reading is KIOSK via the generic GET rule; answers come from the own history only. */
@RestController
@RequiredArgsConstructor
public class TeslaDriveController {

    private final TeslaVehicleService vehicleService;
    private final TeslaDriveService driveService;
    private final TeslaPlaceService placeService;
    private final TeslaDriveDetailService detailService;

    @GetMapping("/v1/tesla/drives")
    public TeslaDrivesResponse drives(@RequestParam(defaultValue = "" + TeslaDriveService.DEFAULT_DAYS) int days) {
        TeslaVehicleSnapshot vehicle = vehicleService.currentVehicle();
        return driveService.drives(vehicle == null ? null : vehicle.vin(), days, placeService.matcher());
    }

    /** One drive with the reads during it and its energy. */
    @GetMapping("/v1/tesla/drives/{id}")
    public TeslaDriveDetailResponse drive(@PathVariable long id) {
        return detailService.detail(id, vehicleService.currentVehicle(), placeService.matcher());
    }

    /** Street addresses at start and end, looked up when a drive is opened (Photon, not Tesla). */
    @GetMapping("/v1/tesla/drives/{id}/addresses")
    public TeslaDriveAddressesResponse addresses(@PathVariable long id) {
        return detailService.addresses(id);
    }
}
