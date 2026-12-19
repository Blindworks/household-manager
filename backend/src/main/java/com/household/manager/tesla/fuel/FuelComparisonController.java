package com.household.manager.tesla.fuel;

import com.household.manager.tesla.dto.FuelComparisonSettingsRequest;
import com.household.manager.tesla.dto.FuelComparisonSettingsResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Comparison car of the Tesla costs (ADMIN via the {@code /v1/tesla/settings/**} matcher). */
@RestController
@RequiredArgsConstructor
public class FuelComparisonController {

    private final FuelComparisonSettingsService settingsService;
    private final FuelPriceService priceService;

    @GetMapping("/v1/tesla/settings/fuel")
    public FuelComparisonSettingsResponse settings() {
        return response(settingsService.current(), null);
    }

    /** Saves and reads the E10 price right away, so the admin sees at once whether the key works. */
    @PutMapping("/v1/tesla/settings/fuel")
    public FuelComparisonSettingsResponse update(@RequestBody FuelComparisonSettingsRequest request) {
        FuelComparisonSettingsService.Values values = settingsService.update(request.carName(),
                request.tankerkoenigApiKey(), request.radiusKm());
        String error = values.apiKeyConfigured() ? priceService.refreshNow() : null;
        return response(values, error);
    }

    private FuelComparisonSettingsResponse response(FuelComparisonSettingsService.Values values, String error) {
        FuelPriceService.LiveQuote quote = priceService.latest();
        return new FuelComparisonSettingsResponse(values.carName(), values.apiKeyConfigured(), values.radiusKm(),
                FuelComparisonSettingsService.MIN_RADIUS_KM, FuelComparisonSettingsService.MAX_RADIUS_KM,
                FuelComparisonSettingsService.MAX_CAR_NAME_LENGTH, FuelPriceService.DEFAULT_CONSUMPTION_L_PER_100KM,
                quote == null ? null : quote.median(), quote == null ? null : quote.min(),
                quote == null ? null : quote.stations(), quote == null ? null : quote.at(), error);
    }
}
