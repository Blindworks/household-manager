package com.household.manager.tesla.drive;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import com.household.manager.model.entity.TeslaDrive;
import com.household.manager.repository.TeslaDriveRepository;
import com.household.manager.tesla.TeslaVehicleRefreshedEvent;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.dto.TeslaDrivesResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeslaDriveServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-30T08:00:00Z");
    private final TeslaDriveRepository repository = mock(TeslaDriveRepository.class);
    private final Clock clock = Clock.fixed(NOW, ZoneId.of("Europe/Berlin"));
    private final TeslaDriveService service = new TeslaDriveService(repository, new JsonMapper(), clock);

    @Test
    void storesAFinishedDriveInLocalTime() {
        service.onRefreshed(new TeslaVehicleRefreshedEvent(state("P", 1000.0, 80, 2.0, 0), true));
        service.onRefreshed(new TeslaVehicleRefreshedEvent(state("P", 1012.5, 76, 4.0, 15), false));

        ArgumentCaptor<TeslaDrive> saved = ArgumentCaptor.forClass(TeslaDrive.class);
        verify(repository).save(saved.capture());
        TeslaDrive drive = saved.getValue();
        assertThat(drive.getStartedAt()).isEqualTo(LocalDateTime.of(2026, 11, 30, 9, 0));
        assertThat(drive.getEndedAt()).isEqualTo(LocalDateTime.of(2026, 11, 30, 9, 15));
        assertThat(drive.getDistanceKm()).isEqualTo(12.5);
        assertThat(drive.getStartAtHome()).isTrue();
        assertThat(drive.getEndAtHome()).isFalse();
        assertThat(drive.getOutsideTemp()).isEqualTo(3.0);
        // same parking spot at both ends: the route keeps one point
        assertThat(drive.getRoute()).isEqualTo("[[50.18,8.73]]");
    }

    @Test
    void aRepositoryErrorDoesNotEscape() {
        when(repository.save(any())).thenThrow(new RuntimeException("db down"));
        service.onRefreshed(new TeslaVehicleRefreshedEvent(state("P", 1000.0, 80, null, 0), true));
        service.onRefreshed(new TeslaVehicleRefreshedEvent(state("P", 1010.0, 78, null, 15), false));
        verify(repository).save(any());
    }

    @Test
    void parkedStatesAloneStoreNothing() {
        service.onRefreshed(new TeslaVehicleRefreshedEvent(state("P", 1000.0, 80, null, 0), true));
        service.onRefreshed(new TeslaVehicleRefreshedEvent(state("P", 1000.0, 79, null, 15), true));
        verify(repository, never()).save(any());
    }

    @Test
    void listsDrivesWithTotalsAndUsage() {
        TeslaDrive row = TeslaDrive.builder().id(7L).vin("VIN")
                .startedAt(LocalDateTime.of(2026, 11, 29, 9, 0)).endedAt(LocalDateTime.of(2026, 11, 29, 9, 30))
                .startOdometerKm(1000.0).endOdometerKm(1020.0).distanceKm(20.0)
                .startBattery(80).endBattery(74).startRangeKm(400.0).endRangeKm(370.5)
                .observed(true).route("[[50.1,8.7],[50.2,8.8]]").build();
        when(repository.findByVinAndStartedAtGreaterThanEqualOrderByStartedAtDesc(eq("VIN"), any()))
                .thenReturn(List.of(row, row));

        TeslaDrivesResponse response = service.drives("VIN", 30);

        assertThat(response.count()).isEqualTo(2);
        assertThat(response.totalDistanceKm()).isEqualTo(40.0);
        TeslaDrivesResponse.Drive drive = response.drives().get(0);
        assertThat(drive.batteryUsed()).isEqualTo(6);
        assertThat(drive.rangeUsedKm()).isEqualTo(29.5);
        assertThat(drive.route()).hasSize(2);
    }

    @Test
    void rejectsAPeriodOutOfRange() {
        assertThatThrownBy(() -> service.drives("VIN", 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.drives("VIN", 366)).isInstanceOf(IllegalArgumentException.class);
    }

    private static TeslaVehicleSnapshot state(String gear, double odometer, int battery, Double temp, int minutes) {
        return TeslaVehicleSnapshot.builder()
                .vin("VIN").shiftState(gear).odometerKm(odometer).batteryLevel(battery).outsideTemp(temp)
                .latitude(50.18).longitude(8.73).measuredAt(NOW.plusSeconds(minutes * 60L)).build();
    }
}
