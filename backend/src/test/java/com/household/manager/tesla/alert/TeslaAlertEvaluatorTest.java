package com.household.manager.tesla.alert;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TeslaAlertEvaluatorTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private static final Instant NOW = Instant.parse("2026-11-29T19:30:00Z"); // 20:30 local

    private final TeslaAlertMemory memory = new TeslaAlertMemory();

    private static TeslaAlertSettings enabled(TeslaAlertType... types) {
        Map<TeslaAlertType, TeslaAlertRule> rules = new EnumMap<>(TeslaAlertType.class);
        for (TeslaAlertType type : types) {
            TeslaAlertRule d = type.defaultRule();
            rules.put(type, new TeslaAlertRule(true, d.threshold(), d.option(), d.time(), null, null));
        }
        return new TeslaAlertSettings(true, true, rules);
    }

    private static TeslaAlertInputs.TeslaAlertInputsBuilder parked() {
        return TeslaAlertInputs.builder().vin("VIN").locked(true).batteryLevel(60).chargingState("Disconnected")
                .pluggedIn(false).atHome(true);
    }

    private List<TeslaAlertType> run(TeslaAlertSettings settings, TeslaAlertInputs in, Instant now) {
        return TeslaAlertEvaluator.evaluate(settings, in, memory, now, ZONE).stream().map(TeslaAlert::type).toList();
    }

    @Test
    void conditionFiresOnceUntilItClears() {
        TeslaAlertSettings s = enabled(TeslaAlertType.BATTERY_BELOW);
        assertThat(run(s, parked().batteryLevel(15).build(), NOW)).containsExactly(TeslaAlertType.BATTERY_BELOW);
        assertThat(run(s, parked().batteryLevel(14).build(), NOW)).isEmpty();
        assertThat(run(s, parked().batteryLevel(40).build(), NOW)).isEmpty();
        assertThat(run(s, parked().batteryLevel(10).build(), NOW)).containsExactly(TeslaAlertType.BATTERY_BELOW);
    }

    @Test
    void unknownValueNeitherFiresNorClears() {
        TeslaAlertSettings s = enabled(TeslaAlertType.BATTERY_BELOW);
        run(s, parked().batteryLevel(15).build(), NOW);
        assertThat(run(s, parked().batteryLevel(null).build(), NOW)).isEmpty();
        assertThat(run(s, parked().batteryLevel(15).build(), NOW)).isEmpty();
    }

    @Test
    void transitionsNeedAPreviousRead() {
        TeslaAlertSettings s = enabled(TeslaAlertType.DRIVE_START, TeslaAlertType.DRIVE_END,
                TeslaAlertType.CHARGING_STARTED, TeslaAlertType.CHARGING_FINISHED, TeslaAlertType.LEAVE_HOME);
        assertThat(run(s, parked().shiftState("D").atHome(false).build(), NOW)).isEmpty();
        assertThat(run(s, parked().build(), NOW)).containsExactly(TeslaAlertType.DRIVE_END);
        assertThat(run(s, parked().chargingState("Charging").pluggedIn(true).build(), NOW))
                .containsExactly(TeslaAlertType.CHARGING_STARTED);
        assertThat(run(s, parked().chargingState("Complete").pluggedIn(true).build(), NOW))
                .containsExactly(TeslaAlertType.CHARGING_FINISHED);
        assertThat(run(s, parked().shiftState("D").atHome(false).build(), NOW))
                .containsExactly(TeslaAlertType.DRIVE_START, TeslaAlertType.LEAVE_HOME);
    }

    @Test
    void leftUnlockedWaitsAndSkipsHome() {
        TeslaAlertSettings s = enabled(TeslaAlertType.LEFT_UNLOCKED);
        assertThat(run(s, parked().locked(false).build(), NOW)).isEmpty(); // at home, option "except home"
        assertThat(run(s, parked().locked(false).atHome(false).build(), NOW)).isEmpty();
        assertThat(run(s, parked().locked(false).atHome(false).build(), NOW.plusSeconds(15 * 60)))
                .containsExactly(TeslaAlertType.LEFT_UNLOCKED);
        assertThat(run(s, parked().locked(false).atHome(false).build(), NOW.plusSeconds(30 * 60))).isEmpty();
    }

    @Test
    void rainNeedsHomeAndAnOpening() {
        TeslaAlertSettings s = enabled(TeslaAlertType.RAIN_WHILE_OPEN);
        assertThat(run(s, parked().raining(true).openings(List.of()).build(), NOW)).isEmpty();
        assertThat(run(s, parked().raining(true).atHome(false).openings(List.of("Kofferraum")).build(), NOW)).isEmpty();
        List<TeslaAlert> alerts = TeslaAlertEvaluator.evaluate(s,
                parked().raining(true).openings(List.of("Kofferraum")).build(), memory, NOW, ZONE);
        assertThat(alerts).singleElement().satisfies(a -> assertThat(a.message()).contains("Kofferraum"));
    }

    @Test
    void softwareUpdateOncePerVersion() {
        TeslaAlertSettings s = enabled(TeslaAlertType.SOFTWARE_UPDATE);
        TeslaAlertInputs in = parked().softwareUpdateStatus("available").softwareUpdateVersion("2026.44.1").build();
        assertThat(run(s, in, NOW)).containsExactly(TeslaAlertType.SOFTWARE_UPDATE);
        assertThat(run(s, in, NOW)).isEmpty();
        assertThat(run(s, parked().softwareUpdateStatus("available").softwareUpdateVersion("2026.44.2").build(), NOW))
                .containsExactly(TeslaAlertType.SOFTWARE_UPDATE);
    }

    @Test
    void softwareInstalledWhenTheVersionChanges() {
        TeslaAlertSettings s = enabled(TeslaAlertType.SOFTWARE_INSTALLED);
        assertThat(run(s, parked().softwareVersion("2026.38.4").build(), NOW)).isEmpty();
        assertThat(run(s, parked().softwareVersion("2026.38.4").build(), NOW)).isEmpty();
        assertThat(run(s, parked().softwareVersion(null).build(), NOW)).isEmpty();
        List<TeslaAlert> alerts = TeslaAlertEvaluator.evaluate(s, parked().softwareVersion("2026.44.1").build(),
                memory, NOW, ZONE);
        assertThat(alerts).extracting(TeslaAlert::message)
                .containsExactly("Software 2026.44.1 installiert (vorher 2026.38.4).");
        assertThat(run(s, parked().softwareVersion("2026.44.1").build(), NOW)).isEmpty();
    }

    @Test
    void softwareInstalledRemembersTheVersionWhileDisabled() {
        run(enabled(), parked().softwareVersion("2026.38.4").build(), NOW);
        run(enabled(), parked().softwareVersion("2026.44.1").build(), NOW);
        assertThat(run(enabled(TeslaAlertType.SOFTWARE_INSTALLED), parked().softwareVersion("2026.44.1").build(), NOW))
                .isEmpty();
    }

    private static TeslaAlertInputs.TeslaAlertInputsBuilder acCharging(int actual, int target, int battery) {
        return parked().chargingState("Charging").pluggedIn(true).fastChargerPresent(false).chargeLimit(80)
                .batteryLevel(battery).chargerActualCurrent(actual).chargeCurrentTarget(target);
    }

    @Test
    void chargingPowerReducedOnlyBelowTheThresholdOnAc() {
        TeslaAlertSettings s = enabled(TeslaAlertType.CHARGING_POWER_REDUCED); // 25 %
        assertThat(run(s, acCharging(13, 16, 50).build(), NOW)).isEmpty();
        assertThat(run(s, acCharging(10, 16, 50).build(), NOW)).containsExactly(TeslaAlertType.CHARGING_POWER_REDUCED);
        assertThat(run(s, acCharging(8, 16, 52).build(), NOW)).isEmpty();
        assertThat(run(s, acCharging(16, 16, 54).build(), NOW)).isEmpty();
        assertThat(run(s, acCharging(10, 16, 56).build(), NOW)).containsExactly(TeslaAlertType.CHARGING_POWER_REDUCED);
    }

    @Test
    void chargingPowerReducedIgnoresTaperDcAndRampUp() {
        TeslaAlertSettings s = enabled(TeslaAlertType.CHARGING_POWER_REDUCED);
        assertThat(run(s, acCharging(5, 16, 78).build(), NOW)).isEmpty();
        assertThat(run(s, acCharging(5, 16, 50).fastChargerPresent(true).build(), NOW)).isEmpty();
        assertThat(run(s, acCharging(5, 16, 50).chargingState("Starting").build(), NOW)).isEmpty();
        assertThat(run(s, acCharging(5, 16, 50).chargeCurrentTarget(null).build(), NOW)).isEmpty();
    }

    @Test
    void notPluggedInAtHomeOncePerDayAfterTheTime() {
        TeslaAlertSettings s = enabled(TeslaAlertType.NOT_PLUGGED_IN_HOME);
        assertThat(run(s, parked().batteryLevel(40).build(), Instant.parse("2026-11-29T18:00:00Z"))).isEmpty();
        assertThat(run(s, parked().batteryLevel(40).build(), NOW)).containsExactly(TeslaAlertType.NOT_PLUGGED_IN_HOME);
        assertThat(run(s, parked().batteryLevel(40).build(), NOW.plusSeconds(3600))).isEmpty();
    }

    @Test
    void climateSafetyRespectsDogOnly() {
        TeslaAlertSettings s = enabled(TeslaAlertType.CLIMATE_SAFETY);
        assertThat(run(s, parked().insideTemp(35.0).climateOn(false).climateKeeperMode("off").build(), NOW)).isEmpty();
        assertThat(run(s, parked().insideTemp(35.0).climateOn(true).build(), NOW))
                .containsExactly(TeslaAlertType.CLIMATE_SAFETY);
    }

    @Test
    void tirePressureBelowThreshold() {
        TeslaAlertSettings s = enabled(TeslaAlertType.TIRE_PRESSURE_LOW);
        assertThat(run(s, parked().tirePressureBar(java.util.Arrays.asList(2.9, 2.4, null, 2.9)).build(), NOW))
                .containsExactly(TeslaAlertType.TIRE_PRESSURE_LOW);
    }

    @Test
    void maintenanceByDateAndKmOncePerDueDate() {
        Map<TeslaAlertType, TeslaAlertRule> rules = new EnumMap<>(TeslaAlertType.class);
        rules.put(TeslaAlertType.CABIN_FILTER, new TeslaAlertRule(true, 24.0, null, null,
                LocalDate.of(2024, 11, 1), null));
        rules.put(TeslaAlertType.TIRE_ROTATION, new TeslaAlertRule(true, 10000.0, null, null, null, 20000.0));
        TeslaAlertSettings s = new TeslaAlertSettings(true, true, rules);
        memory.setLastOdometerKm(29000.0);
        assertThat(TeslaAlertEvaluator.maintenance(s, memory, LocalDate.of(2026, 11, 29)))
                .extracting(TeslaAlert::type).containsExactly(TeslaAlertType.CABIN_FILTER);
        memory.setLastOdometerKm(30500.0);
        assertThat(TeslaAlertEvaluator.maintenance(s, memory, LocalDate.of(2026, 11, 30)))
                .extracting(TeslaAlert::type).containsExactly(TeslaAlertType.TIRE_ROTATION);
        assertThat(TeslaAlertEvaluator.maintenance(s, memory, LocalDate.of(2026, 12, 1))).isEmpty();
    }

    @Test
    void disabledRulesStayQuiet() {
        TeslaAlertSettings s = enabled();
        assertThat(run(s, parked().batteryLevel(5).shiftState("D").build(), NOW)).isEmpty();
        assertThat(run(s, parked().batteryLevel(5).build(), NOW)).isEmpty();
    }
}
