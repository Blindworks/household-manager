package com.household.manager.meterschedule;

import com.household.manager.model.entity.MeterType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Open reminder of the weekly meter reading.
 *
 * @param due        true while at least one meter still lacks its reading since {@code dueAt}
 * @param dueAt      most recent due time of the routine
 * @param missing    meters to enter now, in display order
 * @param lastValues last known reading of each missing meter (hint for the input field)
 */
public record MeterReadingReminder(
        boolean due,
        LocalDateTime dueAt,
        List<MeterType> missing,
        Map<MeterType, BigDecimal> lastValues
) {
}
