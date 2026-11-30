package com.household.manager.tesla.drive;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Deletes drives older than five years, nightly at 03:57. Never throws. */
@Component
@RequiredArgsConstructor
@Slf4j
public class TeslaDriveRetentionJob {

    private final TeslaDriveService service;

    @Scheduled(cron = "0 57 3 * * *")
    public void purge() {
        try {
            int deleted = service.purgeOld();
            log.debug("Tesla drive retention: {} drives deleted", deleted);
        } catch (Exception ex) {
            log.warn("Tesla drive retention failed", ex);
        }
    }
}
