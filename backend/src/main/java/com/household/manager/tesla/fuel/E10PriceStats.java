package com.household.manager.tesla.fuel;

import java.util.List;
import java.util.Optional;

/**
 * The only rule for "the current E10 price near home" (pure): the median price of the open stations with a
 * plausible price (0.5–5 €/l). The median rather than the cheapest because nobody drives to the cheapest
 * station every time, and rather than the mean so one outlier does not move it.
 */
public final class E10PriceStats {

    static final double MIN_PLAUSIBLE = 0.5;
    static final double MAX_PLAUSIBLE = 5;

    /** Median and cheapest price in €/l (three decimals) of {@code stations} open stations. */
    public record Quote(double median, double min, int stations) {
    }

    private E10PriceStats() {
    }

    public static Optional<Quote> quote(List<TankerkoenigClient.Station> stations) {
        List<Double> prices = stations.stream()
                .filter(TankerkoenigClient.Station::open)
                .map(TankerkoenigClient.Station::price)
                .filter(p -> p != null && p >= MIN_PLAUSIBLE && p <= MAX_PLAUSIBLE)
                .sorted()
                .toList();
        if (prices.isEmpty()) {
            return Optional.empty();
        }
        int n = prices.size();
        double median = n % 2 == 1 ? prices.get(n / 2) : (prices.get(n / 2 - 1) + prices.get(n / 2)) / 2;
        return Optional.of(new Quote(round(median), prices.get(0), n));
    }

    static double round(double value) {
        return Math.round(value * 1000) / 1000.0;
    }
}
