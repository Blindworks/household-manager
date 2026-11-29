package com.household.manager.tesla.tires;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Deletes tire pressure history older than a year, nightly at 03:55. Never throws. */
@Component
@RequiredArgsConstructor
@Slf4j
public class TeslaTirePressureRetentionJob {

    private final TeslaTirePressureService service;

    @Scheduled(cron = "0 55 3 * * *")
    public void purge() {
        try {
            int deleted = service.purgeOld();
            log.debug("Tesla tire retention: {} points deleted", deleted);
        } catch (Exception ex) {
            log.warn("Tesla tire retention failed", ex);
        }
    }
}
