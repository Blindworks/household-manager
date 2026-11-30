package com.household.manager.tesla.commandlog;

import com.household.manager.tesla.dto.TeslaCommandLogResponse;
import com.household.manager.tesla.dto.TeslaCommandLogSettingsRequest;
import com.household.manager.tesla.dto.TeslaCommandLogSettingsResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tesla command log. Reading is KIOSK via the generic GET rule; the retention lives under
 * {@code /v1/tesla/settings/**} and is ADMIN. No Tesla request.
 */
@RestController
@RequiredArgsConstructor
public class TeslaCommandLogController {

    private final TeslaCommandLogService logService;
    private final TeslaCommandLogSettingsService settingsService;

    @GetMapping("/v1/tesla/commands")
    public TeslaCommandLogResponse commands(
            @RequestParam(defaultValue = "" + TeslaCommandLogService.DEFAULT_DAYS) int days,
            @RequestParam(defaultValue = "false") boolean onlyFailed,
            @RequestParam(defaultValue = "200") int limit) {
        return logService.list(days, onlyFailed, limit);
    }

    @GetMapping("/v1/tesla/settings/command-log")
    public TeslaCommandLogSettingsResponse settings() {
        return response(settingsService.retentionDays());
    }

    @PutMapping("/v1/tesla/settings/command-log")
    public TeslaCommandLogSettingsResponse updateSettings(@RequestBody TeslaCommandLogSettingsRequest request) {
        return response(settingsService.update(request.retentionDays()));
    }

    private static TeslaCommandLogSettingsResponse response(int days) {
        return new TeslaCommandLogSettingsResponse(days, TeslaCommandLogSettingsService.MIN_RETENTION_DAYS,
                TeslaCommandLogSettingsService.MAX_RETENTION_DAYS);
    }
}
