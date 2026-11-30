package com.household.manager.tesla.sentry;

import com.household.manager.tesla.TeslaVehicleSnapshot;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class TeslaSentryDetectorTest {

    private static final Instant T0 = Instant.parse("2026-11-30T18:00:00Z");
    private final TeslaSentryDetector detector = new TeslaSentryDetector();

    @Test
    void aPeriodRunsFromTheFirstPollWithSentryToTheFirstWithout() {
        assertThat(feed(false, 80, 1000.0, 0)).isEmpty();
        assertThat(feed(true, 80, 1000.0, 15)).isEmpty();
        assertThat(feed(true, 77, 1000.0, 135)).isEmpty();
        TeslaDetectedSentry sentry = feed(false, 77, 1000.0, 150).orElseThrow();

        assertThat(sentry.startedAt()).isEqualTo(at(15));
        assertThat(sentry.endedAt()).isEqualTo(at(150));
        assertThat(sentry.lastOn().at()).isEqualTo(at(135));
        assertThat(sentry.start().batteryLevel()).isEqualTo(80);
        assertThat(sentry.lastOn().batteryLevel()).isEqualTo(77);
        assertThat(sentry.polls()).isEqualTo(2);
        assertThat(sentry.ongoing()).isFalse();
        assertThat(detector.current()).isEmpty();
    }

    @Test
    void aPollWithoutSentryInformationChangesNothing() {
        feed(true, 80, 1000.0, 0);
        assertThat(feed(null, 80, 1000.0, 15)).isEmpty();
        assertThat(detector.current().orElseThrow().polls()).isEqualTo(1);
    }

    @Test
    void anAsleepAnswerEndsThePeriod() {
        feed(true, 80, 1000.0, 0);
        TeslaDetectedSentry sentry = detector.asleep("VIN", at(30)).orElseThrow();
        assertThat(sentry.endedAt()).isEqualTo(at(30));
        assertThat(detector.current()).isEmpty();
    }

    @Test
    void asleepWithoutARunningPeriodDoesNothing() {
        assertThat(detector.asleep("VIN", at(30))).isEmpty();
    }

    @Test
    void anUnseenDriveSplitsThePeriod() {
        feed(true, 80, 1000.0, 0);
        TeslaDetectedSentry first = feed(true, 75, 1020.0, 60).orElseThrow();
        assertThat(first.endedAt()).isEqualTo(at(60));
        assertThat(detector.current().orElseThrow().startedAt()).isEqualTo(at(60));
    }

    @Test
    void aPollNotAfterTheLastOneIsIgnored() {
        feed(true, 80, 1000.0, 15);
        assertThat(feed(false, 80, 1000.0, 15)).isEmpty();
        assertThat(detector.current()).isPresent();
    }

    @Test
    void currentShowsTheRunningPeriod() {
        assertThat(detector.current()).isEmpty();
        feed(true, 80, 1000.0, 0);
        assertThat(detector.current().orElseThrow().ongoing()).isTrue();
    }

    private Optional<TeslaDetectedSentry> feed(Boolean sentry, int battery, Double odometer, int minutes) {
        TeslaVehicleSnapshot snapshot = TeslaVehicleSnapshot.builder()
                .vin("VIN").shiftState("P").sentryMode(sentry).batteryLevel(battery).odometerKm(odometer)
                .measuredAt(at(minutes)).build();
        return detector.update(snapshot, T0, true);
    }

    private static Instant at(int minutes) {
        return T0.plusSeconds(minutes * 60L);
    }
}
