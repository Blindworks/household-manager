package com.household.manager.tesla.charge;

import com.household.manager.tesla.TeslaChargeDetails;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class TeslaChargeDetectorTest {

    private static final Instant T0 = Instant.parse("2026-11-30T18:00:00Z");
    private final TeslaChargeDetector detector = new TeslaChargeDetector();

    @Test
    void aSessionRunsFromTheFirstChargingPollToTheFirstPollWithoutCharging() {
        assertThat(feed("Disconnected", false, 40, null, null, 0)).isEmpty();
        assertThat(feed("Charging", true, 42, 11.0, 1.5, 15)).isEmpty();
        assertThat(feed("Charging", true, 60, 11.2, 14.0, 30)).isEmpty();
        Optional<TeslaDetectedCharge> done = feed("Complete", true, 80, 0.0, 28.4, 45);

        assertThat(done).isPresent();
        TeslaDetectedCharge charge = done.get();
        assertThat(charge.startedAt()).isEqualTo(T0.plusSeconds(15 * 60));
        assertThat(charge.endedAt()).isEqualTo(T0.plusSeconds(45 * 60));
        assertThat(charge.start().batteryLevel()).isEqualTo(42);
        assertThat(charge.end().batteryLevel()).isEqualTo(80);
        assertThat(charge.energyAddedKwh()).isEqualTo(28.4);
        assertThat(charge.maxPowerKw()).isEqualTo(11.2);
        assertThat(charge.polls()).isEqualTo(2);
        assertThat(charge.curve()).hasSize(2);
    }

    @Test
    void aCarWaitingPluggedInStartsAtTheLevelItWaitedAt() {
        feed("Stopped", true, 40, null, 0.0, 0);
        feed("Charging", true, 45, 11.0, 3.0, 15);
        TeslaDetectedCharge charge = feed("Complete", true, 50, null, 6.0, 30).orElseThrow();
        assertThat(charge.start().batteryLevel()).isEqualTo(40);
    }

    @Test
    void unpluggedEndKeepsTheLastChargingValues() {
        feed("Charging", true, 50, 150.0, 20.0, 0);
        TeslaDetectedCharge charge = feed("Disconnected", false, 47, null, null, 15).orElseThrow();
        assertThat(charge.end().batteryLevel()).isEqualTo(50);
        assertThat(charge.energyAddedKwh()).isEqualTo(20.0);
    }

    @Test
    void sleepingEndsARunningSession() {
        feed("Charging", true, 70, 11.0, 5.0, 0);
        Optional<TeslaDetectedCharge> done = detector.asleep("VIN", T0.plusSeconds(3600));
        assertThat(done).isPresent();
        assertThat(done.get().endedAt()).isEqualTo(T0.plusSeconds(3600));
        assertThat(detector.asleep("VIN", T0.plusSeconds(7200))).isEmpty();
    }

    @Test
    void noiseIsDropped() {
        feed("Charging", true, 70, 11.0, 0.05, 0);
        assertThat(feed("Complete", true, 70, null, 0.05, 15)).isEmpty();
    }

    @Test
    void fastChargerIsFlaggedWhenAnyPollReportsIt() {
        feed("Charging", true, 20, 150.0, 10.0, 0, true);
        TeslaDetectedCharge charge = feed("Disconnected", false, 60, null, null, 15).orElseThrow();
        assertThat(charge.fastCharger()).isTrue();
    }

    @Test
    void theRunningSessionIsVisibleUntilItEnds() {
        feed("Stopped", true, 40, null, 0.0, 0);
        assertThat(detector.running("VIN")).isEmpty();
        feed("Charging", true, 45, 11.0, 3.0, 15);
        feed("Charging", true, 52, 11.1, 7.5, 30);

        TeslaDetectedCharge running = detector.running("vin").orElseThrow();
        assertThat(running.startedAt()).isEqualTo(T0.plusSeconds(15 * 60));
        assertThat(running.endedAt()).isEqualTo(T0.plusSeconds(30 * 60));
        assertThat(running.start().batteryLevel()).isEqualTo(40);
        assertThat(running.end().batteryLevel()).isEqualTo(52);
        assertThat(running.energyAddedKwh()).isEqualTo(7.5);
        assertThat(running.curve()).hasSize(2);
        assertThat(detector.running("OTHER")).isEmpty();

        feed("Complete", true, 60, null, 10.0, 45);
        assertThat(detector.running("VIN")).isEmpty();
    }

    private Optional<TeslaDetectedCharge> feed(String state, boolean plugged, int battery, Double power,
                                                Double energy, int minutes) {
        return feed(state, plugged, battery, power, energy, minutes, null);
    }

    private Optional<TeslaDetectedCharge> feed(String state, boolean plugged, int battery, Double power,
                                                Double energy, int minutes, Boolean fast) {
        TeslaVehicleSnapshot snapshot = TeslaVehicleSnapshot.builder()
                .vin("VIN").chargingState(state).pluggedIn(plugged).batteryLevel(battery).chargerPowerKw(power)
                .charge(TeslaChargeDetails.builder().energyAddedKwh(energy).fastChargerPresent(fast).build())
                .measuredAt(T0.plusSeconds(minutes * 60L)).build();
        return detector.update(snapshot, T0, true);
    }
}
