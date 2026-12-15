package com.household.manager.tesla.cost;

import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.dto.TeslaChargingCostsResponse;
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
 * Charging cost forecast and statistics. Reading is KIOSK via the generic GET rule; the prices live under
 * {@code /v1/tesla/settings/**} and are ADMIN (also reading). Answers come from the own history only.
 */
@RestController
@RequiredArgsConstructor
public class TeslaCostController {

    private final TeslaVehicleService vehicleService;
    private final TeslaCostForecastService forecastService;
    private final TeslaCostSettingsService settingsService;
    private final TeslaChargingCostService chargingCostService;

    /** @param days basis window up to today, 7–365 */
    @GetMapping("/v1/tesla/cost-forecast")
    public TeslaCostForecastResponse forecast(
            @RequestParam(defaultValue = "" + TeslaCostForecastService.DEFAULT_DAYS) int days) {
        TeslaVehicleSnapshot vehicle = vehicleService.currentVehicle();
        return forecastService.forecast(vehicle == null ? null : vehicle.vin(), days);
    }

    /**
     * @param group   WEEK, MONTH or YEAR
     * @param periods number of periods up to the current one, 1–60 (default 12, for years 5)
     */
    @GetMapping("/v1/tesla/charging-costs")
    public TeslaChargingCostsResponse chargingCosts(@RequestParam(defaultValue = "MONTH") String group,
                                                    @RequestParam(required = false) Integer periods) {
        TeslaChargingCostCalculator.Group g = TeslaChargingCostService.parseGroup(group);
        TeslaVehicleSnapshot vehicle = vehicleService.currentVehicle();
        return chargingCostService.costs(vehicle == null ? null : vehicle.vin(), g,
                periods == null ? TeslaChargingCostService.defaultPeriods(g) : periods);
    }

    @GetMapping("/v1/tesla/settings/cost")
    public TeslaCostSettingsResponse settings() {
        return response(settingsService.current());
    }

    @PutMapping("/v1/tesla/settings/cost")
    public TeslaCostSettingsResponse updateSettings(@RequestBody TeslaCostSettingsRequest request) {
        return response(settingsService.update(request.homePricePerKwh(), request.superchargerPricePerKwh(),
                request.otherPricePerKwh(), request.acLossPercent(), request.dcLossPercent(), request.fuelPricePerLiter(),
                request.fuelConsumptionLPer100Km()));
    }

    private static TeslaCostSettingsResponse response(TeslaCostSettingsService.Values values) {
        return new TeslaCostSettingsResponse(values.homePricePerKwh(), values.superchargerPricePerKwh(),
                values.otherPricePerKwh(), values.acLossPercent(), values.dcLossPercent(), values.fuelPricePerLiter(),
                values.fuelConsumptionLPer100Km(),
                TeslaCostSettingsService.MIN_PRICE, TeslaCostSettingsService.MAX_PRICE,
                TeslaCostSettingsService.MIN_LOSS_PERCENT, TeslaCostSettingsService.MAX_LOSS_PERCENT,
                TeslaCostSettingsService.MIN_FUEL_PRICE, TeslaCostSettingsService.MAX_FUEL_PRICE,
                TeslaCostSettingsService.MIN_FUEL_CONSUMPTION, TeslaCostSettingsService.MAX_FUEL_CONSUMPTION);
    }
}
