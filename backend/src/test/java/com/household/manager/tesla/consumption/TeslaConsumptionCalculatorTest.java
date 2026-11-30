package com.household.manager.tesla.consumption;

import com.household.manager.model.entity.TeslaDrive;
import com.household.manager.tesla.consumption.TeslaConsumptionCalculator.Basis;
import com.household.manager.tesla.consumption.TeslaConsumptionCalculator.Group;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TeslaConsumptionCalculatorTest {

    private static TeslaDrive drive(LocalDate day, double km, Double startRange, Double endRange, Integer startBattery,
                                    Integer endBattery, Double temp) {
        return TeslaDrive.builder()
                .startedAt(day.atTime(8, 0)).endedAt(day.atTime(9, 0))
                .startOdometerKm(1000.0).endOdometerKm(1000.0 + km).distanceKm(km)
                .startRangeKm(startRange).endRangeKm(endRange)
                .startBattery(startBattery).endBattery(endBattery).outsideTemp(temp).build();
    }

    private static final LocalDate MON = LocalDate.of(2026, 11, 23);

    @Test
    void ratedRangeBasisUsesRangeShareOfCapacity() {
        // 50 km rated range of 500 km = 10 % of 75 kWh = 7.5 kWh over 40 km
        var r = TeslaConsumptionCalculator.calculate(
                List.of(drive(MON, 40, 400.0, 350.0, 80, 70, 4.0)), Group.DAY, 500.0, 75.0);
        assertThat(r.basis()).isEqualTo(Basis.RATED_RANGE);
        assertThat(r.energyKwh()).isEqualTo(7.5);
        assertThat(r.whPerKm()).isEqualTo(188.0);
        assertThat(r.periods()).hasSize(1);
        assertThat(r.periods().get(0).whPerKm()).isEqualTo(188.0);
    }

    @Test
    void batteryBasisWithoutFullRangeNeedsFiftyKilometres() {
        var shortDrive = TeslaConsumptionCalculator.calculate(
                List.of(drive(MON, 40, 400.0, 350.0, 80, 70, null)), Group.DAY, null, 75.0);
        assertThat(shortDrive.basis()).isEqualTo(Basis.BATTERY);
        assertThat(shortDrive.energyKwh()).isEqualTo(7.5);
        assertThat(shortDrive.whPerKm()).isNull();

        var longer = TeslaConsumptionCalculator.calculate(List.of(drive(MON, 40, 400.0, 350.0, 80, 70, null),
                drive(MON, 40, 350.0, 300.0, 70, 60, null)), Group.DAY, null, 75.0);
        assertThat(longer.whPerKm()).isEqualTo(188.0);
    }

    @Test
    void noCapacityMeansNoEnergyButDistance() {
        var r = TeslaConsumptionCalculator.calculate(
                List.of(drive(MON, 40, 400.0, 350.0, 80, 70, 4.0)), Group.DAY, 500.0, null);
        assertThat(r.basis()).isNull();
        assertThat(r.distanceKm()).isEqualTo(40.0);
        assertThat(r.energyKwh()).isNull();
        assertThat(r.whPerKm()).isNull();
        assertThat(r.drivesUsed()).isZero();
    }

    @Test
    void implausibleDrivesCountForDistanceOnly() {
        // range went up: an unseen charge
        var r = TeslaConsumptionCalculator.calculate(List.of(drive(MON, 40, 400.0, 350.0, 80, 70, null),
                drive(MON, 20, 300.0, 350.0, 60, 70, null)), Group.DAY, 500.0, 75.0);
        assertThat(r.drives()).isEqualTo(2);
        assertThat(r.drivesUsed()).isEqualTo(1);
        assertThat(r.distanceKm()).isEqualTo(60.0);
        assertThat(r.whPerKm()).isEqualTo(188.0);
    }

    @Test
    void groupsByWeekAndMonth() {
        var drives = List.of(drive(MON, 20, 400.0, 375.0, null, null, null),
                drive(MON.plusDays(6), 20, 375.0, 350.0, null, null, null),
                drive(MON.plusDays(7), 20, 350.0, 325.0, null, null, null));
        var weeks = TeslaConsumptionCalculator.calculate(drives, Group.WEEK, 500.0, 75.0);
        assertThat(weeks.periods()).extracting(TeslaConsumptionCalculator.Period::start)
                .containsExactly(MON, MON.plusDays(7));
        assertThat(weeks.periods().get(0).drives()).isEqualTo(2);
        var months = TeslaConsumptionCalculator.calculate(drives, Group.MONTH, 500.0, 75.0);
        assertThat(months.periods()).extracting(TeslaConsumptionCalculator.Period::start)
                .containsExactly(LocalDate.of(2026, 11, 1));
    }

    @Test
    void temperatureBandsAreFiveDegreesWide() {
        var r = TeslaConsumptionCalculator.calculate(List.of(drive(MON, 20, 400.0, 375.0, null, null, -0.5),
                drive(MON, 20, 375.0, 350.0, null, null, 4.9), drive(MON, 20, 350.0, 330.0, null, null, 12.0),
                drive(MON, 20, 330.0, 310.0, null, null, null)), Group.DAY, 500.0, 75.0);
        assertThat(r.temperatures()).extracting(TeslaConsumptionCalculator.TemperatureBand::fromC)
                .containsExactly(-5, 0, 10);
        // 25 km of 500 = 3.75 kWh over 20 km
        assertThat(r.temperatures().get(0).whPerKm()).isEqualTo(188.0);
        assertThat(r.temperatures().get(2).whPerKm()).isEqualTo(150.0);
    }
}
