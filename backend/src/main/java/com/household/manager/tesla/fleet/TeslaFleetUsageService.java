package com.household.manager.tesla.fleet;

import com.household.manager.service.ApplicationSettingsService;
import com.household.manager.tesla.fleet.dto.TeslaFleetUsageResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Counts the billable Fleet API requests per calendar month (UTC, like Tesla's billing) and
 * turns them into costs. Counters live in {@code application_settings}, category
 * {@value #CATEGORY}, key {@code <yyyy-MM>.<category>}. Neither recording nor reading ever
 * throws: a failed count must not break a command.
 *
 * <p>The counts are our own view: requests made before this counter existed, or from other
 * apps with the same Tesla account, are missing. Tesla's invoice on developer.tesla.com is
 * the binding figure.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TeslaFleetUsageService {

    static final String CATEGORY = "TESLA_FLEET_USAGE";

    private final ApplicationSettingsService applicationSettings;
    private final Clock clock;

    private YearMonth loadedMonth;
    private final Map<FleetBillingCategory, Long> counts = new EnumMap<>(FleetBillingCategory.class);

    /** Counts one billed request. */
    public synchronized void record(FleetBillingCategory category) {
        try {
            YearMonth month = currentMonth();
            ensureLoaded(month);
            long next = counts.getOrDefault(category, 0L) + 1;
            counts.put(category, next);
            applicationSettings.saveSetting(CATEGORY, key(month, category), Long.toString(next));
        } catch (RuntimeException ex) {
            log.warn("Tesla usage not counted: {}", ex.getMessage());
        }
    }

    /**
     * Usage and cost of the current month, a projection to month end and the previous month.
     *
     * @param pollInterval interval of the regular reads, for the steady-state estimate
     */
    public synchronized TeslaFleetUsageResponse usage(Duration pollInterval) {
        YearMonth month = currentMonth();
        Map<FleetBillingCategory, Long> current = read(month);
        Map<FleetBillingCategory, Long> previous = read(month.minusMonths(1));
        BigDecimal total = cost(current);

        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        double elapsedDays = today.getDayOfMonth() - 1
                + clock.instant().atZone(ZoneOffset.UTC).toLocalTime().toSecondOfDay() / 86400.0;
        BigDecimal projected = elapsedDays < 0.25 ? null
                : total.multiply(BigDecimal.valueOf(month.lengthOfMonth() / elapsedDays))
                        .setScale(2, RoundingMode.HALF_UP);

        long readsPerMonth = pollInterval == null || pollInterval.isZero() ? 0
                : Duration.ofDays(month.lengthOfMonth()).toMinutes() / Math.max(1, pollInterval.toMinutes());
        BigDecimal pollingEstimate = FleetBillingCategory.DATA.getPricePerRequestUsd()
                .multiply(BigDecimal.valueOf(readsPerMonth)).setScale(2, RoundingMode.HALF_UP);

        List<TeslaFleetUsageResponse.Item> items = new ArrayList<>();
        for (FleetBillingCategory category : FleetBillingCategory.values()) {
            long count = current.getOrDefault(category, 0L);
            items.add(new TeslaFleetUsageResponse.Item(category, category.getLabel(), count,
                    category.getPricePerRequestUsd(), category.getPricePerRequestUsd()
                    .multiply(BigDecimal.valueOf(count)).setScale(2, RoundingMode.HALF_UP)));
        }
        return new TeslaFleetUsageResponse(month.toString(), items, total, FleetBillingCategory.MONTHLY_CREDIT_USD,
                projected, readsPerMonth, pollingEstimate, month.minusMonths(1).toString(), cost(previous));
    }

    private Map<FleetBillingCategory, Long> read(YearMonth month) {
        Map<FleetBillingCategory, Long> result = new EnumMap<>(FleetBillingCategory.class);
        try {
            Map<String, String> raw = applicationSettings.getSettingsByCategory(CATEGORY);
            for (FleetBillingCategory category : FleetBillingCategory.values()) {
                String value = raw.get(key(month, category));
                if (value != null) {
                    result.put(category, Long.parseLong(value.trim()));
                }
            }
        } catch (RuntimeException ex) {
            log.warn("Tesla usage not readable: {}", ex.getMessage());
        }
        return result;
    }

    private void ensureLoaded(YearMonth month) {
        if (!month.equals(loadedMonth)) {
            counts.clear();
            counts.putAll(read(month));
            loadedMonth = month;
        }
    }

    private static BigDecimal cost(Map<FleetBillingCategory, Long> counts) {
        BigDecimal sum = BigDecimal.ZERO;
        for (Map.Entry<FleetBillingCategory, Long> entry : counts.entrySet()) {
            sum = sum.add(entry.getKey().getPricePerRequestUsd().multiply(BigDecimal.valueOf(entry.getValue())));
        }
        return sum.setScale(2, RoundingMode.HALF_UP);
    }

    private YearMonth currentMonth() {
        return YearMonth.now(clock.withZone(ZoneOffset.UTC));
    }

    private static String key(YearMonth month, FleetBillingCategory category) {
        return month + "." + category.name().toLowerCase(java.util.Locale.ROOT);
    }
}
