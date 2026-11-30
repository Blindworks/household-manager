package com.household.manager.tesla.charge;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Deletes charging sessions older than five years, nightly at 03:58. Never throws. */
@Component
@RequiredArgsConstructor
@Slf4j
public class TeslaChargeRetentionJob {

    private final TeslaChargeService service;

    @Scheduled(cron = "0 58 3 * * *")
    public void purge() {
        try {
            int deleted = service.purgeOld();
            log.debug("Tesla charge retention: {} sessions deleted", deleted);
        } catch (Exception ex) {
            log.warn("Tesla charge retention failed", ex);
        }
    }
}
