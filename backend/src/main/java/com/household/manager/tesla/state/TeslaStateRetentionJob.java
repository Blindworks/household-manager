package com.household.manager.tesla.state;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Deletes state reads older than one year, nightly at 03:53. Never throws. */
@Component
@RequiredArgsConstructor
@Slf4j
public class TeslaStateRetentionJob {

    private final TeslaStateHistoryService service;

    @Scheduled(cron = "0 53 3 * * *")
    public void purge() {
        try {
            int deleted = service.purgeOld();
            log.debug("Tesla state retention: {} reads deleted", deleted);
        } catch (Exception ex) {
            log.warn("Tesla state retention failed", ex);
        }
    }
}
