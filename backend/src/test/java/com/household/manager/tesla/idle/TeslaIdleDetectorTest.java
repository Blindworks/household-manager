package com.household.manager.tesla.idle;

import com.household.manager.tesla.TeslaVehicleSnapshot;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class TeslaIdleDetectorTest {

    private static final Instant T0 = Instant.parse("2026-11-30T18:00:00Z");
    private final TeslaIdleDetector detector = new TeslaIdleDetector();

    @Test
    void aPeriodRunsFromTheFirstParkedPollToTheLastBeforeDriving() {
        assertThat(feed("D", null, 80, 1000.0, 0)).isEmpty();
        assertThat(feed("P", null, 79, 1010.0, 15)).isEmpty();
        assertThat(feed("P", null, 78, 1010.0, 75)).isEmpty();
        TeslaDetectedIdle idle = feed("D", null, 77, 1011.0, 90).orElseThrow();

        assertThat(idle.startedAt()).isEqualTo(at(15));
        assertThat(idle.endedAt()).isEqualTo(at(75));
        assertThat(idle.start().batteryLevel()).isEqualTo(79);
        assertThat(idle.end().batteryLevel()).isEqualTo(78);
        assertThat(idle.polls()).isEqualTo(2);
        assertThat(idle.ongoing()).isFalse();
    }

    @Test
    void sleepExtendsThePeriodAndIsCounted() {
        feed("P", null, 80, 1000.0, 0);
        detector.asleep("VIN", at(60));
        detector.asleep("VIN", at(120));
        TeslaDetectedIdle idle = feed("D", null, 79, 1001.0, 135).orElseThrow();

        assertThat(idle.endedAt()).isEqualTo(at(120));
        assertThat(idle.end().at()).isEqualTo(at(0));
        // first interval half (fell asleep in between), second full
        assertThat(idle.asleepSeconds()).isEqualTo(30 * 60 + 60 * 60);
    }

    @Test
    void chargingEndsAPeriod() {
        feed("P", "Stopped", 50, 1000.0, 0);
        feed("P", "Stopped", 50, 1000.0, 45);
        assertThat(feed("P", "Charging", 51, 1000.0, 60)).isPresent();
    }

    @Test
    void anUnseenDriveSplitsThePeriod() {
        feed("P", null, 80, 1000.0, 0);
        Optional<TeslaDetectedIdle> first = feed("P", null, 75, 1020.0, 60);
        assertThat(first).isEmpty();
        // period shorter than 30 min (only the first poll) is dropped, a new one started at minute 60
        assertThat(detector.current().orElseThrow().startedAt()).isEqualTo(at(60));
    }

    @Test
    void anUnseenChargeSplitsThePeriod() {
        feed("P", null, 50, 1000.0, 0);
        feed("P", null, 50, 1000.0, 45);
        TeslaDetectedIdle idle = feed("P", null, 70, 1000.0, 90).orElseThrow();
        assertThat(idle.endedAt()).isEqualTo(at(45));
        assertThat(detector.current().orElseThrow().start().batteryLevel()).isEqualTo(70);
    }

    @Test
    void aBatteryRiseOfOnePointIsNoise() {
        feed("P", null, 50, 1000.0, 0);
        feed("P", null, 51, 1000.0, 45);
        assertThat(detector.current().orElseThrow().startedAt()).isEqualTo(at(0));
    }

    @Test
    void shortStopsAreDropped() {
        feed("P", null, 80, 1000.0, 0);
        feed("P", null, 80, 1000.0, 15);
        assertThat(feed("D", null, 80, 1001.0, 20)).isEmpty();
    }

    @Test
    void currentShowsTheRunningPeriod() {
        assertThat(detector.current()).isEmpty();
        feed("P", null, 80, 1000.0, 0);
        assertThat(detector.current().orElseThrow().ongoing()).isTrue();
    }

    private Optional<TeslaDetectedIdle> feed(String gear, String chargingState, int battery, Double odometer,
                                             int minutes) {
        TeslaVehicleSnapshot snapshot = TeslaVehicleSnapshot.builder()
                .vin("VIN").shiftState(gear).chargingState(chargingState).batteryLevel(battery).odometerKm(odometer)
                .measuredAt(at(minutes)).build();
        return detector.update(snapshot, T0, true);
    }

    private static Instant at(int minutes) {
        return T0.plusSeconds(minutes * 60L);
    }
}
