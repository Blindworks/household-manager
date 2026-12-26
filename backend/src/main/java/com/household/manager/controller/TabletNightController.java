package com.household.manager.controller;

import com.household.manager.tablet.TabletNightService;
import com.household.manager.tablet.TabletNightSettings;
import com.household.manager.tablet.TabletNightStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Night rest of the wall tablet. Status, pause and resume are KIOSK (button on the tablet),
 * the settings are ADMIN via the method-less {@code /v1/admin/**} matcher.
 */
@RestController
@RequiredArgsConstructor
public class TabletNightController {

    private final TabletNightService service;

    @GetMapping("/v1/tablet-night")
    public TabletNightStatus status() {
        return service.status();
    }

    @PostMapping("/v1/tablet-night/pause")
    public TabletNightStatus pause() {
        return service.pause();
    }

    @PostMapping("/v1/tablet-night/resume")
    public TabletNightStatus resume() {
        return service.resume();
    }

    @GetMapping("/v1/admin/tablet-night/settings")
    public TabletNightSettings settings() {
        return service.settings();
    }

    @PutMapping("/v1/admin/tablet-night/settings")
    public TabletNightSettings update(@RequestBody TabletNightSettings request) {
        return service.update(request);
    }
}
