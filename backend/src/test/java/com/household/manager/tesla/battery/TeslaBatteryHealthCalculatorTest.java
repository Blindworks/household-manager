package com.household.manager.tesla.battery;

import com.household.manager.model.entity.TeslaCharge;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TeslaBatteryHealthCalculatorTest {

    private static TeslaCharge charge(int from, int to, Double kwh, Double endRangeKm) {
        return TeslaCharge.builder()
                .startedAt(LocalDateTime.of(2026, 11, 1, 20, 0))
                .endedAt(LocalDateTime.of(2026, 11, 2, 2, 0))
                .startBattery(from).endBattery(to).energyAddedKwh(kwh).endRangeKm(endRangeKm)
                .odometerKm(12000.0).build();
    }

    @Test
    void capacityFromEnergyAndBatteryAdded() {
        var sample = TeslaBatteryHealthCalculator.sample(charge(30, 80, 37.5, 400.0));
        assertThat(sample.capacityKwh()).isEqualTo(75.0);
        assertThat(sample.maxRangeKm()).isEqualTo(500.0);
    }

    @Test
    void smallSessionsYieldNoSample() {
        assertThat(TeslaBatteryHealthCalculator.sample(charge(70, 80, 4.0, 400.0))).isNull();
    }

    @Test
    void tooFewPointsGiveOnlyMaxRange() {
        var sample = TeslaBatteryHealthCalculator.sample(charge(70, 80, 7.5, 400.0));
        assertThat(sample.capacityKwh()).isNull();
        assertThat(sample.maxRangeKm()).isEqualTo(500.0);
    }

    @Test
    void lowEndBatteryGivesNoMaxRange() {
        var sample = TeslaBatteryHealthCalculator.sample(charge(10, 40, 22.5, 200.0));
        assertThat(sample.capacityKwh()).isEqualTo(75.0);
        assertThat(sample.maxRangeKm()).isNull();
    }

    @Test
    void implausibleCapacityIsDropped() {
        var sample = TeslaBatteryHealthCalculator.sample(charge(20, 40, 60.0, 200.0));
        assertThat(sample).isNull();
    }

    @Test
    void healthFromRangeWhenOriginalRangeKnown() {
        var result = TeslaBatteryHealthCalculator.calculate(
                List.of(charge(30, 80, 36.0, 380.0), charge(20, 90, 50.4, 427.5)), 75.0, 500.0);
        assertThat(result.maxRangeKm()).isEqualTo(475.0);
        assertThat(result.healthPercent()).isEqualTo(95.0);
        assertThat(result.basis()).isEqualTo("RANGE");
        assertThat(result.capacityKwh()).isEqualTo(72.0);
        assertThat(result.energyChargedKwh()).isEqualTo(86.4);
        assertThat(result.cycles()).isEqualTo(1.2);
    }

    @Test
    void healthFromCapacityWithoutOriginalRange() {
        var result = TeslaBatteryHealthCalculator.calculate(List.of(charge(30, 80, 36.0, 380.0)), 75.0, null);
        assertThat(result.healthPercent()).isEqualTo(96.0);
        assertThat(result.basis()).isEqualTo("CAPACITY");
    }

    @Test
    void noOriginalValuesMeansNoHealthButCyclesFromEstimate() {
        var result = TeslaBatteryHealthCalculator.calculate(List.of(charge(30, 80, 36.0, 380.0)), null, null);
        assertThat(result.healthPercent()).isNull();
        assertThat(result.basis()).isNull();
        assertThat(result.cycles()).isEqualTo(0.5);
    }

    @Test
    void noSessionsGivesEmptyResult() {
        var result = TeslaBatteryHealthCalculator.calculate(List.of(), 75.0, 500.0);
        assertThat(result.sessions()).isZero();
        assertThat(result.capacityKwh()).isNull();
        assertThat(result.healthPercent()).isNull();
        assertThat(result.cycles()).isEqualTo(0.0);
    }

    @Test
    void medianUsesOnlyTheLastTenSamples() {
        List<Double> values = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            values.add(100.0);
        }
        for (int i = 0; i < 10; i++) {
            values.add(70.0 + i);
        }
        values.add(null);
        assertThat(TeslaBatteryHealthCalculator.recentMedian(values)).isEqualTo(74.5);
    }
}
