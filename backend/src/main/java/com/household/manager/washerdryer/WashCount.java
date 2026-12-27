package com.household.manager.washerdryer;

import java.time.LocalDateTime;

/**
 * Wash counter with the drum cleaning reminder.
 *
 * @param washesSinceCleaning washes since the last drum cleaning
 * @param totalWashes         all washes counted so far
 * @param threshold           washes after which the drum needs its cleaning program
 * @param pushEnabled         send a push once the threshold is reached
 * @param lastCleanedAt       when the cleaning was last confirmed, null if never
 */
public record WashCount(
        int washesSinceCleaning,
        int totalWashes,
        int threshold,
        boolean pushEnabled,
        LocalDateTime lastCleanedAt
) {

    public boolean isCleaningDue() {
        return washesSinceCleaning >= threshold;
    }
}
