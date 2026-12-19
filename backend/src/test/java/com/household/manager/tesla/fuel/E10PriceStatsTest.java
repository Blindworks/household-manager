package com.household.manager.tesla.fuel;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class E10PriceStatsTest {

    private static TankerkoenigClient.Station station(Double price, boolean open) {
        return new TankerkoenigClient.Station("S", "B", price, open, 1.0);
    }

    @Test
    void medianOfOpenStationsWithPlausiblePrice() {
        var quote = E10PriceStats.quote(List.of(
                station(1.799, true), station(1.659, true), station(1.729, true), station(1.749, true),
                station(1.399, false), station(null, true), station(0.0, true)));
        assertThat(quote).isPresent();
        assertThat(quote.get().median()).isEqualTo(1.739);
        assertThat(quote.get().min()).isEqualTo(1.659);
        assertThat(quote.get().stations()).isEqualTo(4);
    }

    @Test
    void emptyWithoutOpenStation() {
        assertThat(E10PriceStats.quote(List.of(station(1.7, false)))).isEmpty();
    }
}
