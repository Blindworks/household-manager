package com.household.manager.tesla.fleet.dto;

import com.household.manager.tesla.fleet.FleetBillingCategory;

import java.math.BigDecimal;
import java.util.List;

/**
 * Fleet API usage of the current month in USD.
 *
 * @param projectedUsd       current cost extrapolated to month end, {@code null} on the first hours of a month
 * @param readsPerMonth      regular reads per month at the current poll interval
 * @param pollingEstimateUsd what those regular reads alone cost per month
 */
public record TeslaFleetUsageResponse(
        String month,
        List<Item> items,
        BigDecimal totalUsd,
        BigDecimal monthlyCreditUsd,
        BigDecimal projectedUsd,
        long readsPerMonth,
        BigDecimal pollingEstimateUsd,
        String previousMonth,
        BigDecimal previousTotalUsd) {

    public record Item(FleetBillingCategory category, String label, long count,
                       BigDecimal pricePerRequestUsd, BigDecimal costUsd) {
    }
}
