package com.household.manager.tesla.drive;

import com.household.manager.tesla.TeslaVehicleSnapshot;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class TeslaDriveDetectorTest {

    private static final Instant T0 = Instant.parse("2026-11-30T07:00:00Z");

    private final TeslaDriveDetector detector = new TeslaDriveDetector();

    @Test
    void observedDriveRunsFromLastParkedToFirstParkedState() {
        detector.update(state("P", 1000.0, 50.18, 8.73, 80, 0, null), T0, true);
        assertThat(detector.update(state("D", 1005.0, 50.20, 8.75, 79, 15, 62.0), T0, false)).isEmpty();
        assertThat(detector.update(state("D", 1012.0, 50.22, 8.77, 77, 30, 110.0), T0, false)).isEmpty();

        Optional<TeslaDetectedDrive> drive = detector.update(state("P", 1020.4, 50.25, 8.80, 75, 45, null), T0, false);

        assertThat(drive).isPresent();
        assertThat(drive.get().distanceKm()).isEqualTo(20.4);
        assertThat(drive.get().observed()).isTrue();
        assertThat(drive.get().maxSpeedKmh()).isEqualTo(110.0);
        assertThat(drive.get().start().at()).isEqualTo(T0);
        assertThat(drive.get().start().atHome()).isTrue();
        assertThat(drive.get().end().at()).isEqualTo(T0.plusSeconds(45 * 60));
        assertThat(drive.get().route()).hasSize(4);
    }

    @Test
    void driveBetweenTwoPollsIsFoundByTheOdometer() {
        detector.update(state("P", 1000.0, 50.18, 8.73, 80, 0, null), T0, true);

        Optional<TeslaDetectedDrive> drive = detector.update(state("P", 1008.0, 50.25, 8.80, 77, 15, null), T0, false);

        assertThat(drive).isPresent();
        assertThat(drive.get().observed()).isFalse();
        assertThat(drive.get().maxSpeedKmh()).isNull();
        assertThat(drive.get().route()).hasSize(2);
    }

    @Test
    void parkedStatesWithoutOdometerChangeAreNoDrive() {
        detector.update(state("P", 1000.0, 50.18, 8.73, 80, 0, null), T0, true);
        assertThat(detector.update(state("P", 1000.1, 50.18, 8.73, 80, 15, null), T0, true)).isEmpty();
        assertThat(detector.update(state(null, 1000.2, 50.18, 8.73, 80, 30, null), T0, true)).isEmpty();
    }

    @Test
    void asleepMovesTheStartOfTheNextDriveForward() {
        detector.update(state("P", 1000.0, 50.18, 8.73, 80, 0, null), T0, true);
        detector.asleep("VIN", T0.plusSeconds(3600));

        Optional<TeslaDetectedDrive> drive = detector.update(state("P", 1010.0, 50.25, 8.80, 77, 90, null), T0, false);

        assertThat(drive.get().start().at()).isEqualTo(T0.plusSeconds(3600));
    }

    @Test
    void firstStateAfterRestartStartsNoDriveAndStatesWithoutOdometerAreIgnored() {
        assertThat(detector.update(state("P", 1000.0, 50.18, 8.73, 80, 0, null), T0, true)).isEmpty();
        assertThat(detector.update(state("P", null, 50.25, 8.80, 77, 15, null), T0, false)).isEmpty();
        assertThat(detector.update(state("P", 1009.0, 50.25, 8.80, 77, 30, null), T0, false)).isPresent();
    }

    @Test
    void odometerGoingBackStartsOver() {
        detector.update(state("P", 1000.0, 50.18, 8.73, 80, 0, null), T0, true);
        assertThat(detector.update(state("P", 900.0, 50.18, 8.73, 80, 15, null), T0, true)).isEmpty();
        assertThat(detector.update(state("P", 905.0, 50.2, 8.8, 79, 30, null), T0, false)).isPresent();
    }

    private static TeslaVehicleSnapshot state(String gear, Double odometer, double lat, double lon, int battery,
                                              int minutes, Double speed) {
        return TeslaVehicleSnapshot.builder()
                .vin("VIN")
                .shiftState(gear)
                .odometerKm(odometer)
                .latitude(lat)
                .longitude(lon)
                .batteryLevel(battery)
                .speedKmh(speed)
                .measuredAt(T0.plusSeconds(minutes * 60L))
                .build();
    }
}
