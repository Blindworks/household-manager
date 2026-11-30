package com.household.manager.tesla.battery;

import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.dto.TeslaBatteryResponse;
import com.household.manager.tesla.dto.TeslaBatterySettingsRequest;
import com.household.manager.tesla.dto.TeslaBatterySettingsResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Battery health. Reading is KIOSK via the generic GET rule; the original values live under
 * {@code /v1/tesla/settings/**} and are ADMIN (also reading). Answers come from the own history only.
 */
@RestController
@RequiredArgsConstructor
public class TeslaBatteryController {

    private final TeslaVehicleService vehicleService;
    private final TeslaBatteryHealthService healthService;
    private final TeslaBatterySettingsService settingsService;

    @GetMapping("/v1/tesla/battery")
    public TeslaBatteryResponse battery() {
        TeslaVehicleSnapshot vehicle = vehicleService.currentVehicle();
        return healthService.health(vehicle == null ? null : vehicle.vin());
    }

    @GetMapping("/v1/tesla/settings/battery")
    public TeslaBatterySettingsResponse settings() {
        return response(settingsService.current());
    }

    @PutMapping("/v1/tesla/settings/battery")
    public TeslaBatterySettingsResponse updateSettings(@RequestBody TeslaBatterySettingsRequest request) {
        return response(settingsService.update(request.originalCapacityKwh(), request.originalMaxRangeKm()));
    }

    private static TeslaBatterySettingsResponse response(TeslaBatterySettingsService.Values values) {
        return new TeslaBatterySettingsResponse(values.originalCapacityKwh(), values.originalMaxRangeKm(),
                TeslaBatterySettingsService.MIN_CAPACITY_KWH, TeslaBatterySettingsService.MAX_CAPACITY_KWH,
                TeslaBatterySettingsService.MIN_MAX_RANGE_KM, TeslaBatterySettingsService.MAX_MAX_RANGE_KM);
    }
}
