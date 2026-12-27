package com.household.manager.washerdryer;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Wash counter for everybody in the household; its settings are under the admin API. */
@RestController
@RequestMapping("/v1/washer")
@RequiredArgsConstructor
public class WashCounterController {

    private final WashCounterService washCounterService;

    @GetMapping("/wash-count")
    public WashCount getWashCount() {
        return washCounterService.current();
    }

    /** The drum cleaning program was run: the counter starts again from zero. */
    @PostMapping("/drum-cleaned")
    public WashCount markDrumCleaned() {
        return washCounterService.markDrumCleaned();
    }
}
