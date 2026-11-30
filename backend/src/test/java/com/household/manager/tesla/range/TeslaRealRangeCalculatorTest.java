package com.household.manager.tesla.range;

import com.household.manager.model.entity.TeslaDrive;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TeslaRealRangeCalculatorTest {

    private static TeslaDrive drive(double km, Double startRange, Double endRange, Integer startBattery,
                                    Integer endBattery) {
        return TeslaDrive.builder()
                .startedAt(LocalDateTime.of(2026, 11, 1, 8, 0)).endedAt(LocalDateTime.of(2026, 11, 1, 9, 0))
                .startOdometerKm(1000.0).endOdometerKm(1000.0 + km).distanceKm(km)
                .startRangeKm(startRange).endRangeKm(endRange)
                .startBattery(startBattery).endBattery(endBattery).build();
    }

    @Test
    void efficiencyIsDistancePerRatedRangeUsed() {
        var r = TeslaRealRangeCalculator.calculate(
                List.of(drive(40, 400.0, 350.0, 80, 70), drive(40, 350.0, 300.0, 70, 60)),
                null, 300.0, 60, 500.0, 75.0);
        assertThat(r.drivesUsed()).isEqualTo(2);
        assertThat(r.efficiencyPercent()).isEqualTo(80.0);
        assertThat(r.realRangeKm()).isEqualTo(240.0);
        assertThat(r.ratedFullRangeKm()).isEqualTo(500.0);
        assertThat(r.realFullRangeKm()).isEqualTo(400.0);
        // 20 % of 75 kWh over 80 km
        assertThat(r.consumptionWhPerKm()).isEqualTo(188.0);
    }

    @Test
    void longDrivesWeighMore() {
        var r = TeslaRealRangeCalculator.calculate(
                List.of(drive(90, 400.0, 300.0, null, null), drive(10, 300.0, 280.0, null, null)),
                null, null, null, null, null);
        assertThat(r.efficiencyPercent()).isEqualTo(83.3);
        assertThat(r.realRangeKm()).isNull();
        assertThat(r.consumptionWhPerKm()).isNull();
    }

    @Test
    void implausibleDrivesAreSkipped() {
        assertThat(TeslaRealRangeCalculator.counts(drive(0.5, 400.0, 399.0, 80, 80))).isFalse();
        assertThat(TeslaRealRangeCalculator.counts(drive(20, 300.0, 350.0, 60, 70))).isFalse();
        assertThat(TeslaRealRangeCalculator.counts(drive(50, 300.0, 290.0, 60, 58))).isFalse();
        assertThat(TeslaRealRangeCalculator.counts(drive(20, 300.0, null, 60, 58))).isFalse();
        assertThat(TeslaRealRangeCalculator.counts(drive(20, 300.0, 275.0, 60, 55))).isTrue();
    }

    @Test
    void basisTakesNewestDrivesUpToTheDistance() {
        var old = drive(100, 400.0, 300.0, null, null);
        var newer = drive(30, 300.0, 250.0, null, null);
        var newest = drive(30, 250.0, 200.0, null, null);
        assertThat(TeslaRealRangeCalculator.basis(List.of(old, newer, newest), 50.0)).containsExactly(newer, newest);
        var r = TeslaRealRangeCalculator.calculate(List.of(old, newer, newest), 50.0, null, null, null, null);
        assertThat(r.efficiencyPercent()).isEqualTo(60.0);
    }

    @Test
    void unknownBelowMinimumDistance() {
        var r = TeslaRealRangeCalculator.calculate(List.of(drive(10, 300.0, 290.0, 60, 58)),
                null, 290.0, 58, null, 75.0);
        assertThat(r.efficiencyPercent()).isNull();
        assertThat(r.realRangeKm()).isNull();
        assertThat(r.consumptionWhPerKm()).isNull();
    }

    @Test
    void fullRangeIsExtrapolatedWithoutBatteryHealth() {
        var r = TeslaRealRangeCalculator.calculate(List.of(drive(40, 400.0, 350.0, 80, 70)),
                null, 250.0, 50, null, null);
        assertThat(r.ratedFullRangeKm()).isEqualTo(500.0);
        assertThat(r.realFullRangeKm()).isEqualTo(400.0);
        var low = TeslaRealRangeCalculator.calculate(List.of(drive(40, 400.0, 350.0, 80, 70)),
                null, 50.0, 10, null, null);
        assertThat(low.ratedFullRangeKm()).isNull();
    }
}
