package com.household.manager.tesla.cost;

import com.household.manager.tesla.cost.TeslaChargingCostCalculator.Charge;
import com.household.manager.tesla.cost.TeslaChargingCostCalculator.Drive;
import com.household.manager.tesla.cost.TeslaChargingCostCalculator.Fuel;
import com.household.manager.tesla.cost.TeslaChargingCostCalculator.Group;
import com.household.manager.tesla.cost.TeslaCostForecastCalculator.Kind;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class TeslaChargingCostCalculatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);
    private static final Fuel FUEL = new Fuel(1.80, 7.0);

    @Test
    void periodStartsAndWindow() {
        assertThat(TeslaChargingCostCalculator.periodStart(TODAY, Group.WEEK)).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(TeslaChargingCostCalculator.periodStart(TODAY, Group.MONTH)).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(TeslaChargingCostCalculator.periodStart(TODAY, Group.YEAR)).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(TeslaChargingCostCalculator.windowStart(TODAY, Group.MONTH, 3)).isEqualTo(LocalDate.of(2026, 10, 1));
    }

    @Test
    void sumsCostPerPeriodWithAcLossAndSavings() {
        LocalDate from = TeslaChargingCostCalculator.windowStart(TODAY, Group.MONTH, 3);
        var r = TeslaChargingCostCalculator.calculate(List.of(
                        new Charge(LocalDate.of(2026, 10, 5), Kind.HOME, null, 1L, "Garage", null, true, 50, 0.30),
                        new Charge(LocalDate.of(2026, 11, 7), Kind.SUPERCHARGER, null, null, null, null, false, 40, 0.50),
                        new Charge(LocalDate.of(2026, 9, 30), Kind.HOME, null, 1L, "Garage", null, true, 99, 0.30)),
                List.of(new Drive(LocalDate.of(2026, 10, 6), 300), new Drive(LocalDate.of(2026, 11, 8), 200)),
                Group.MONTH, from, TODAY, 10, 0, FUEL);

        assertThat(r.periods()).extracting(TeslaChargingCostCalculator.Period::start)
                .containsExactly(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 1));
        var october = r.periods().get(0).sum();
        // 50 kWh AC + 10 % loss = 55 kWh × 0.30 = 16.50 €; combustion 300 km × 7 l × 1.80 € = 37.80 €
        assertThat(october.gridKwh()).isEqualTo(55.0);
        assertThat(october.cost()).isEqualTo(16.5);
        assertThat(october.combustionCost()).isEqualTo(37.8);
        assertThat(october.savings()).isEqualTo(21.3);
        assertThat(october.costPer100Km()).isEqualTo(5.5);
        assertThat(r.periods().get(2).sum().sessions()).isZero();

        assertThat(r.total().cost()).isEqualTo(36.5);
        assertThat(r.total().distanceKm()).isEqualTo(500.0);
        assertThat(r.total().savings()).isEqualTo(26.5);
    }

    @Test
    void combustionUsesThePriceOfEachDriveDay() {
        LocalDate from = TeslaChargingCostCalculator.windowStart(TODAY, Group.MONTH, 1);
        var r = TeslaChargingCostCalculator.calculate(List.of(),
                List.of(new Drive(LocalDate.of(2026, 12, 1), 100, 1.70), new Drive(LocalDate.of(2026, 12, 1), 100)),
                Group.MONTH, from, TODAY, 10, 0, new Fuel(1.80, 6.5));
        // 100 km × 6.5 l × 1.70 € = 11.05 € plus 100 km × 6.5 l × 1.80 € (current price) = 11.70 €
        assertThat(r.total().combustionCost()).isEqualTo(22.75);
    }

    @Test
    void noCombustionCostWhenADriveHasNoPrice() {
        LocalDate from = TeslaChargingCostCalculator.windowStart(TODAY, Group.MONTH, 1);
        var r = TeslaChargingCostCalculator.calculate(List.of(), List.of(new Drive(TODAY, 100)),
                Group.MONTH, from, TODAY, 10, 0, new Fuel(null, 6.5));
        assertThat(r.total().combustionCost()).isNull();
    }

    @Test
    void dcSessionsAddTheChargerLoss() {
        // the car reports 23.9 kWh added, the DC charger billed about 27 kWh
        assertThat(TeslaChargingCostCalculator.gridKwh(23.9, false, 10, 13)).isCloseTo(27.0, within(0.01));
        assertThat(TeslaChargingCostCalculator.gridKwh(50, true, 10, 13)).isCloseTo(55.0, within(0.0001));
    }

    @Test
    void ranksPlacesByEnergyAndFlagsMissingPrices() {
        var r = TeslaChargingCostCalculator.calculate(List.of(
                        new Charge(TODAY, Kind.OTHER, null, null, null, null, false, 10, null),
                        new Charge(TODAY, Kind.OTHER, "123", 1L, "Aldi Süd", 11.0, false, 30, 0.30),
                        new Charge(TODAY, Kind.OTHER, "123", 1L, "Aldi Süd", 11.0, false, 30, 0.30)),
                List.of(), Group.YEAR, LocalDate.of(2026, 1, 1), TODAY, 0, 0, new Fuel(null, null));

        assertThat(r.places()).extracting(TeslaChargingCostCalculator.Place::name)
                .containsExactly("Aldi Süd", "Unterwegs (ohne Ort)");
        var favorite = r.places().get(0);
        assertThat(favorite.key()).isEqualTo("station:123");
        assertThat(favorite.stationId()).isEqualTo("123");
        assertThat(favorite.placeId()).isNull();
        assertThat(favorite.sessions()).isEqualTo(2);
        assertThat(favorite.chargerPowerKw()).isEqualTo(11.0);
        assertThat(favorite.sharePercent()).isEqualTo(85.7);
        var other = r.places().get(1);
        assertThat(other.cost()).isNull();
        assertThat(other.priceMissing()).isTrue();
        assertThat(r.total().priceMissing()).isTrue();
        assertThat(r.total().combustionCost()).isNull();
        assertThat(r.total().savings()).isNull();
    }
}
