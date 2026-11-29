package com.household.manager.tesla;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class TeslaParkingTrackerTest {

    private static final Instant T0 = Instant.parse("2026-11-29T08:00:00Z");

    private final TeslaParkingTracker tracker = new TeslaParkingTracker();

    @Test
    void firstParkedSnapshotAfterRestartIsAMinimum() {
        tracker.update(parked("VIN", 50.18, 8.73, T0), T0);

        assertThat(tracker.parkedSince()).isEqualTo(T0);
        assertThat(tracker.isMinimum()).isTrue();
    }

    @Test
    void drivingEndsParkingAndTheNextStopStartsAnExactPeriod() {
        tracker.update(parked("VIN", 50.18, 8.73, T0), T0);
        tracker.update(driving(T0.plusSeconds(600)), T0.plusSeconds(600));
        assertThat(tracker.parkedSince()).isNull();

        Instant stop = T0.plusSeconds(1800);
        tracker.update(parked("VIN", 50.20, 8.70, stop), stop);

        assertThat(tracker.parkedSince()).isEqualTo(stop);
        assertThat(tracker.isMinimum()).isFalse();
    }

    @Test
    void staysParkedDespiteGpsNoise() {
        tracker.update(parked("VIN", 50.18, 8.73, T0), T0);
        tracker.update(parked("VIN", 50.1805, 8.7305, T0.plusSeconds(900)), T0.plusSeconds(900));

        assertThat(tracker.parkedSince()).isEqualTo(T0);
    }

    @Test
    void jumpBetweenTwoPollsCountsAsAnUnseenDrive() {
        tracker.update(parked("VIN", 50.18, 8.73, T0), T0);
        Instant later = T0.plusSeconds(3600);
        tracker.update(parked("VIN", 50.25, 8.80, later), later);

        assertThat(tracker.parkedSince()).isEqualTo(later);
        assertThat(tracker.isMinimum()).isFalse();
    }

    @Test
    void withoutPositionNothingIsTracked() {
        tracker.update(parked("VIN", null, null, T0), T0);

        assertThat(tracker.parkedSince()).isNull();
        assertThat(tracker.isMinimum()).isFalse();
    }

    @Test
    void anotherCarStartsOver() {
        tracker.update(parked("VIN", 50.18, 8.73, T0), T0);
        tracker.update(driving(T0.plusSeconds(60)), T0.plusSeconds(60));
        Instant later = T0.plusSeconds(120);
        tracker.update(parked("OTHER", 50.18, 8.73, later), later);

        assertThat(tracker.parkedSince()).isEqualTo(later);
        assertThat(tracker.isMinimum()).isTrue();
    }

    private static TeslaVehicleSnapshot parked(String vin, Double lat, Double lon, Instant at) {
        return TeslaVehicleSnapshot.builder().vin(vin).latitude(lat).longitude(lon).shiftState("P")
                .measuredAt(at).build();
    }

    private static TeslaVehicleSnapshot driving(Instant at) {
        return TeslaVehicleSnapshot.builder().vin("VIN").latitude(50.19).longitude(8.72).shiftState("D")
                .measuredAt(at).build();
    }
}
