package com.household.manager.tesla.commandlog;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Deletes command log rows older than the retention set on Admin → Tesla, nightly at 03:52. Never throws. */
@Component
@RequiredArgsConstructor
@Slf4j
public class TeslaCommandLogRetentionJob {

    private final TeslaCommandLogService service;

    @Scheduled(cron = "0 52 3 * * *")
    public void purge() {
        try {
            int deleted = service.purgeOld();
            log.debug("Tesla command log retention: {} rows deleted", deleted);
        } catch (Exception ex) {
            log.warn("Tesla command log retention failed", ex);
        }
    }
}
