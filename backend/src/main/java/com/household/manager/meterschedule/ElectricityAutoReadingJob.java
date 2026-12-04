package com.household.manager.meterschedule;

import com.household.manager.systemlog.SystemJobMonitor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Checks every minute whether the weekly electricity reading is due and records it from the
 * sensor. Catches up later the same day after a restart. Never throws.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ElectricityAutoReadingJob {

    private final MeterReadingRoutineService routineService;
    private final SystemJobMonitor jobMonitor;

    @Scheduled(fixedDelay = 60_000, initialDelay = 90_000)
    public void tick() {
        try {
            if (routineService.recordElectricityIfDue() == MeterReadingRoutineService.AutoOutcome.DISABLED) {
                jobMonitor.reportInactive("Automatischer Stromzählerstand ist ausgeschaltet");
            }
        } catch (IllegalStateException | IllegalArgumentException ex) {
            log.warn("Electricity meter reading not recorded: {}", ex.getMessage());
            jobMonitor.reportFailure("Stromzählerstand: " + ex.getMessage());
        } catch (Exception ex) {
            log.warn("Electricity meter reading failed", ex);
            jobMonitor.reportFailure("Stromzählerstand: " + ex.getMessage());
        }
    }
}
