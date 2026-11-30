package com.household.manager.tesla.idle;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Deletes parking periods older than five years, nightly at 03:59. Never throws. */
@Component
@RequiredArgsConstructor
@Slf4j
public class TeslaIdleRetentionJob {

    private final TeslaIdleService service;

    @Scheduled(cron = "0 59 3 * * *")
    public void purge() {
        try {
            int deleted = service.purgeOld();
            log.debug("Tesla idle retention: {} periods deleted", deleted);
        } catch (Exception ex) {
            log.warn("Tesla idle retention failed", ex);
        }
    }
}
