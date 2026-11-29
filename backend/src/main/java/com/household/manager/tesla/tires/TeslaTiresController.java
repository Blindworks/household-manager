package com.household.manager.tesla.tires;

import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.dto.TeslaTireHistoryResponse;
import com.household.manager.tesla.dto.TeslaTireSettingsRequest;
import com.household.manager.tesla.dto.TeslaTireSettingsResponse;
import com.household.manager.tesla.dto.TeslaTiresResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Tire pressures. Reading is KIOSK via the generic GET rule; the warning threshold lives under
 * {@code /v1/tesla/settings/**} and is ADMIN (also reading). Answers come from memory and the
 * own history, never from Tesla.
 */
@RestController
@RequiredArgsConstructor
public class TeslaTiresController {

    private final TeslaVehicleService vehicleService;
    private final TeslaTirePressureService tireService;
    private final TeslaTireSettingsService settingsService;

    @GetMapping("/v1/tesla/vehicle/tires")
    public TeslaTiresResponse current() {
        if (!vehicleService.isConfigured()) {
            return new TeslaTiresResponse(false, null, null, null, null, null, null,
                    settingsService.lowPressureBar(), List.of(), null);
        }
        return tireService.view(vehicleService.currentVehicle());
    }

    @GetMapping("/v1/tesla/vehicle/tires/history")
    public TeslaTireHistoryResponse history(
            @RequestParam(defaultValue = "" + TeslaTirePressureService.DEFAULT_HISTORY_DAYS) int days) {
        TeslaVehicleSnapshot vehicle = vehicleService.currentVehicle();
        return tireService.history(vehicle == null ? null : vehicle.vin(), days,
                vehicle == null ? null : vehicle.tirePressure());
    }

    @GetMapping("/v1/tesla/settings/tires")
    public TeslaTireSettingsResponse settings() {
        return settingsResponse(settingsService.lowPressureBar());
    }

    @PutMapping("/v1/tesla/settings/tires")
    public TeslaTireSettingsResponse updateSettings(@RequestBody TeslaTireSettingsRequest request) {
        return settingsResponse(settingsService.update(request.lowPressureBar()));
    }

    private static TeslaTireSettingsResponse settingsResponse(double value) {
        return new TeslaTireSettingsResponse(value, TeslaTireSettingsService.MIN_LOW_PRESSURE_BAR,
                TeslaTireSettingsService.MAX_LOW_PRESSURE_BAR);
    }
}
