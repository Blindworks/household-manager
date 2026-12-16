package com.household.manager.mcp;

import com.household.manager.tesla.TeslaVehicleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * The one rule "the Tesla stands at home right now" for opening the front door by voice. Only a
 * fresh read counts; otherwise the car is read once (a billed Fleet data call, never a wake-up).
 * A sleeping car is never at home for this purpose: whoever talks to Grok in the car keeps it awake.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class CarAtHomeCheck {

    static final Duration MAX_READ_AGE = Duration.ofMinutes(2);

    private final TeslaVehicleService teslaVehicleService;

    /** Throws {@link McpToolException} with the reason unless the car is at home. */
    void requireCarAtHome() {
        if (!teslaVehicleService.isConfigured()) {
            throw new McpToolException("Das Auto ist nicht eingerichtet, deshalb öffne ich die Haustür nicht.");
        }
        Boolean atHome = teslaVehicleService.freshAtHome(MAX_READ_AGE);
        if (!Boolean.TRUE.equals(atHome)) {
            try {
                teslaVehicleService.refresh();
            } catch (RuntimeException ex) {
                log.warn("Tesla read for the front door check failed: {}", ex.getMessage());
            }
            atHome = teslaVehicleService.freshAtHome(MAX_READ_AGE);
        }
        if (atHome == null) {
            throw new McpToolException(
                    "Ich kann gerade nicht feststellen, ob das Auto zu Hause steht, deshalb öffne ich die Haustür nicht.");
        }
        if (!atHome) {
            throw new McpToolException(
                    "Das Auto steht nicht zu Hause. Die Haustür öffne ich nur, wenn das Auto davor steht.");
        }
    }
}
