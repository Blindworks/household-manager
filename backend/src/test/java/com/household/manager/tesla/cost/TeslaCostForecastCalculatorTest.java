package com.household.manager.tesla.cost;

import com.household.manager.charging.supercharger.SuperchargerSite;
import com.household.manager.tesla.cost.TeslaCostForecastCalculator.Kind;
import com.household.manager.tesla.cost.TeslaCostForecastCalculator.Session;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TeslaCostForecastCalculatorTest {

    private static final List<SuperchargerSite> SITES = List.of(
            new SuperchargerSite("1", "Frankfurt", "", "Frankfurt", 50.1, 8.6, 12, 250, true, "OPEN"));

    @Test
    void classifiesHomeSuperchargerAndOther() {
        assertThat(TeslaCostForecastCalculator.classify(true, true, 50.1, 8.6, SITES)).isEqualTo(Kind.HOME);
        assertThat(TeslaCostForecastCalculator.classify(false, true, 50.1005, 8.6, SITES)).isEqualTo(Kind.SUPERCHARGER);
        // DC far from any Supercharger, and AC next to one
        assertThat(TeslaCostForecastCalculator.classify(false, true, 50.2, 8.6, SITES)).isEqualTo(Kind.OTHER);
        assertThat(TeslaCostForecastCalculator.classify(false, false, 50.1, 8.6, SITES)).isEqualTo(Kind.OTHER);
        assertThat(TeslaCostForecastCalculator.classify(null, null, null, null, SITES)).isEqualTo(Kind.OTHER);
    }

    @Test
    void surchargesLossOnAcAndProjectsTheBasisWindow() {
        var r = TeslaCostForecastCalculator.calculate(List.of(
                new Session(Kind.HOME, true, 100, 0.30),
                new Session(Kind.SUPERCHARGER, false, 50, 0.50)), 10, 0, 30, 1000);
        // home: 110 kWh × 0.30 = 33.00; Supercharger: 50 × 0.50 = 25.00
        assertThat(r.cost()).isEqualTo(58.0);
        assertThat(r.gridKwh()).isEqualTo(160.0);
        assertThat(r.buckets()).extracting(TeslaCostForecastCalculator.Bucket::cost).containsExactly(33.0, 25.0);
        assertThat(r.perMonth()).isEqualTo(58.81);
        assertThat(r.perYear()).isEqualTo(706.0);
        assertThat(r.perFiveYears()).isEqualTo(3528.0);
        assertThat(r.costPer100Km()).isEqualTo(5.8);
        assertThat(r.priceMissing()).isFalse();
    }

    @Test
    void missingPriceLeavesTheKindOutAndHidesCostPerKm() {
        var r = TeslaCostForecastCalculator.calculate(List.of(
                new Session(Kind.HOME, false, 10, 0.30),
                new Session(Kind.OTHER, false, 20, null)), 10, 0, 10, 500);
        assertThat(r.cost()).isEqualTo(3.0);
        assertThat(r.priceMissing()).isTrue();
        assertThat(r.buckets()).filteredOn(b -> b.kind() == Kind.OTHER)
                .singleElement().satisfies(b -> {
                    assertThat(b.cost()).isNull();
                    assertThat(b.priceMissing()).isTrue();
                });
        assertThat(r.costPer100Km()).isNull();
    }

    @Test
    void withoutSessionsThereIsNoForecast() {
        var r = TeslaCostForecastCalculator.calculate(List.of(), 10, 0, 30, 0);
        assertThat(r.sessions()).isZero();
        assertThat(r.perMonth()).isNull();
        assertThat(r.buckets()).isEmpty();
    }
}
