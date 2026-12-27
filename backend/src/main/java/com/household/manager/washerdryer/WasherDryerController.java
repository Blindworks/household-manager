package com.household.manager.washerdryer;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API of the washer/dryer detection. ADMIN via the method-less {@code /v1/admin/**}
 * matcher in {@code SecurityConfig}; the state itself is readable for everybody as entities.
 */
@RestController
@RequestMapping("/v1/admin/washer-dryer")
@RequiredArgsConstructor
public class WasherDryerController {

    private final WasherDryerSettingsService settingsService;
    private final WasherDryerDetector detector;
    private final WashCounterService washCounterService;

    @GetMapping("/settings")
    public WasherDryerSettings getSettings() {
        return settingsService.current();
    }

    @PutMapping("/settings")
    public WasherDryerSettings updateSettings(@RequestBody WasherDryerSettings request) {
        return settingsService.update(request);
    }

    @GetMapping("/status")
    public WasherDryerStatusDto getStatus() {
        return WasherDryerStatusDto.from(detector.current());
    }

    @PutMapping("/wash-count")
    public WashCount updateWashCount(@RequestBody WashCountUpdateRequest request) {
        return washCounterService.update(request);
    }
}
