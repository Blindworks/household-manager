package com.household.manager.tesla.cost;

import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.dto.TeslaCostForecastResponse;
import com.household.manager.tesla.dto.TeslaCostSettingsRequest;
import com.household.manager.tesla.dto.TeslaCostSettingsResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Charging cost forecast. Reading is KIOSK via the generic GET rule; the prices live under
 * {@code /v1/tesla/settings/**} and are ADMIN (also reading). Answers come from the own history only.
 */
@RestController
@RequiredArgsConstructor
public class TeslaCostController {

    private final TeslaVehicleService vehicleService;
    private final TeslaCostForecastService forecastService;
    private final TeslaCostSettingsService settingsService;

    /** @param days basis window up to today, 7–365 */
    @GetMapping("/v1/tesla/cost-forecast")
    public TeslaCostForecastResponse forecast(
            @RequestParam(defaultValue = "" + TeslaCostForecastService.DEFAULT_DAYS) int days) {
        TeslaVehicleSnapshot vehicle = vehicleService.currentVehicle();
        return forecastService.forecast(vehicle == null ? null : vehicle.vin(), days);
    }

    @GetMapping("/v1/tesla/settings/cost")
    public TeslaCostSettingsResponse settings() {
        return response(settingsService.current());
    }

    @PutMapping("/v1/tesla/settings/cost")
    public TeslaCostSettingsResponse updateSettings(@RequestBody TeslaCostSettingsRequest request) {
        return response(settingsService.update(request.homePricePerKwh(), request.superchargerPricePerKwh(),
                request.otherPricePerKwh(), request.acLossPercent()));
    }

    private static TeslaCostSettingsResponse response(TeslaCostSettingsService.Values values) {
        return new TeslaCostSettingsResponse(values.homePricePerKwh(), values.superchargerPricePerKwh(),
                values.otherPricePerKwh(), values.acLossPercent(),
                TeslaCostSettingsService.MIN_PRICE, TeslaCostSettingsService.MAX_PRICE,
                TeslaCostSettingsService.MIN_LOSS_PERCENT, TeslaCostSettingsService.MAX_LOSS_PERCENT);
    }
}
