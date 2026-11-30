package com.household.manager.tesla.sentry;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Deletes sentry periods older than five years, nightly at 03:54. Never throws. */
@Component
@RequiredArgsConstructor
@Slf4j
public class TeslaSentryRetentionJob {

    private final TeslaSentryService service;

    @Scheduled(cron = "0 54 3 * * *")
    public void purge() {
        try {
            int deleted = service.purgeOld();
            log.debug("Tesla sentry retention: {} periods deleted", deleted);
        } catch (Exception ex) {
            log.warn("Tesla sentry retention failed", ex);
        }
    }
}
