package com.household.manager.tesla.weather;

import com.household.manager.tesla.dto.TeslaWeatherResponse;
import com.household.manager.tesla.dto.TeslaWeatherSettingsRequest;
import com.household.manager.tesla.dto.TeslaWeatherSettingsResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Weather at the car. Reading is KIOSK via the generic GET rule and answers from memory (never a Tesla or
 * weather request); the settings live under {@code /v1/tesla/settings/**} and are ADMIN.
 */
@RestController
@RequiredArgsConstructor
public class TeslaWeatherController {

    private final TeslaWeatherService weatherService;
    private final TeslaWeatherSettingsService settingsService;

    @GetMapping("/v1/tesla/weather")
    public TeslaWeatherResponse weather() {
        return weatherService.view();
    }

    @GetMapping("/v1/tesla/settings/weather")
    public TeslaWeatherSettingsResponse settings() {
        return response(settingsService.current());
    }

    @PutMapping("/v1/tesla/settings/weather")
    public TeslaWeatherSettingsResponse updateSettings(@RequestBody TeslaWeatherSettingsRequest request) {
        TeslaWeatherSettingsService.Values values = settingsService.update(request.enabled(),
                request.frostThresholdC());
        weatherService.onSettingsChanged();
        return response(values);
    }

    private static TeslaWeatherSettingsResponse response(TeslaWeatherSettingsService.Values values) {
        return new TeslaWeatherSettingsResponse(values.enabled(), values.frostThresholdC(),
                TeslaWeatherSettingsService.MIN_FROST_THRESHOLD_C, TeslaWeatherSettingsService.MAX_FROST_THRESHOLD_C);
    }
}
