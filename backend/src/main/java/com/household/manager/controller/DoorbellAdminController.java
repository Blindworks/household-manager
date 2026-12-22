package com.household.manager.controller;

import com.household.manager.blink.BlinkSidecarClient;
import com.household.manager.blink.BlinkSidecarClient.DoorbellStatus;
import com.household.manager.blink.DoorbellService;
import com.household.manager.blink.DoorbellSettings;
import com.household.manager.blink.DoorbellSettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Admin API of the doorbell dialog. ADMIN via the method-less {@code /v1/admin/**} matcher. */
@RestController
@RequestMapping("/v1/admin/doorbell")
@RequiredArgsConstructor
public class DoorbellAdminController {

    private final DoorbellSettingsService settingsService;
    private final DoorbellService doorbellService;
    private final BlinkSidecarClient sidecarClient;

    @GetMapping("/settings")
    public DoorbellSettings getSettings() {
        return settingsService.current();
    }

    @PutMapping("/settings")
    public DoorbellSettings updateSettings(@RequestBody DoorbellSettings request) {
        return settingsService.update(request);
    }

    /** Whether the sidecar is connected to Google's push service and hears presses. */
    @GetMapping("/status")
    public DoorbellStatus getStatus() {
        return sidecarClient.doorbellStatus();
    }

    @PostMapping("/test")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void testRing() {
        doorbellService.testRing();
    }
}
