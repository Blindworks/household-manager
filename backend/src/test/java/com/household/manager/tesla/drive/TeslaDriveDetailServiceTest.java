package com.household.manager.tesla.drive;

import com.household.manager.exception.ResourceNotFoundException;
import com.household.manager.model.entity.TeslaDrive;
import com.household.manager.model.entity.TeslaStatePoint;
import com.household.manager.repository.TeslaDriveRepository;
import com.household.manager.repository.TeslaStatePointRepository;
import com.household.manager.tesla.consumption.TeslaConsumptionService;
import com.household.manager.tesla.dto.TeslaDriveAddressesResponse;
import com.household.manager.tesla.dto.TeslaDriveDetailResponse;
import com.household.manager.tesla.place.TeslaPlaceMatcher;
import com.household.manager.tesla.state.TeslaVehicleStateKind;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TeslaDriveDetailServiceTest {

    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 6, 12, 5);
    private static final LocalDateTime END = LocalDateTime.of(2026, 12, 6, 13, 23);

    private final TeslaDriveRepository driveRepository = mock(TeslaDriveRepository.class);
    private final TeslaStatePointRepository pointRepository = mock(TeslaStatePointRepository.class);
    private final TeslaConsumptionService consumption = mock(TeslaConsumptionService.class);
    private final TeslaDriveAddressService addresses = mock(TeslaDriveAddressService.class);
    private final TeslaDriveService driveService = new TeslaDriveService(driveRepository, new JsonMapper(),
            Clock.fixed(Instant.parse("2026-12-09T08:00:00Z"), ZoneId.of("Europe/Berlin")));
    private final TeslaDriveDetailService service = new TeslaDriveDetailService(driveRepository, pointRepository,
            driveService, consumption, addresses);

    @Test
    void combinesDriveReadsAndEnergy() {
        when(driveRepository.findById(7L)).thenReturn(Optional.of(drive(true)));
        when(pointRepository.findByVinAndRecordedAtGreaterThanEqualAndRecordedAtLessThanEqualOrderByRecordedAtAscIdAsc(
                "VIN1", START, END)).thenReturn(List.of(
                point(START, TeslaVehicleStateKind.ONLINE, null, 18.0, 2.0, false),
                point(START.plusMinutes(30), TeslaVehicleStateKind.DRIVING, 118.0, 20.5, 1.0, true),
                point(END, TeslaVehicleStateKind.ONLINE, 0.0, 21.0, -0.5, null)));
        when(consumption.driveEnergy(any(), any())).thenReturn(
                new TeslaConsumptionService.DriveEnergy(20.5, 186.0, "RATED_RANGE"));

        TeslaDriveDetailResponse r = service.detail(7L, null, new TeslaPlaceMatcher(List.of()));

        assertThat(r.durationMinutes()).isEqualTo(78);
        assertThat(r.averageSpeedKmh()).isEqualTo(85.0);
        assertThat(r.energyKwh()).isEqualTo(20.5);
        assertThat(r.whPerKm()).isEqualTo(186.0);
        assertThat(r.efficiencyPercent()).isEqualTo(72.0);
        assertThat(r.insideTempStart()).isEqualTo(18.0);
        assertThat(r.insideTempEnd()).isEqualTo(21.0);
        assertThat(r.outsideTempStart()).isEqualTo(2.0);
        assertThat(r.outsideTempEnd()).isEqualTo(-0.5);
        assertThat(r.climateOn()).isTrue();
        assertThat(r.samples()).hasSize(3);
        assertThat(r.samples().get(1).speedKmh()).isEqualTo(118.0);
        assertThat(r.drive().distanceKm()).isEqualTo(110.2);
    }

    @Test
    void looksUpBothAddressesSeparately() {
        when(driveRepository.findById(7L)).thenReturn(Optional.of(drive(true)));
        when(addresses.addressAt(50.1, 8.7)).thenReturn("Hauptstraße 1, 61118 Bad Vilbel");
        when(addresses.addressAt(50.8, 8.77)).thenReturn(null);

        TeslaDriveAddressesResponse r = service.addresses(7L);

        assertThat(r.startAddress()).isEqualTo("Hauptstraße 1, 61118 Bad Vilbel");
        assertThat(r.endAddress()).isNull();
    }

    @Test
    void aDriveBetweenTwoPollsHasNoAverageSpeed() {
        when(driveRepository.findById(7L)).thenReturn(Optional.of(drive(false)));
        when(consumption.driveEnergy(any(), any())).thenReturn(new TeslaConsumptionService.DriveEnergy(null, null, null));

        TeslaDriveDetailResponse r = service.detail(7L, null, new TeslaPlaceMatcher(List.of()));

        assertThat(r.averageSpeedKmh()).isNull();
        assertThat(r.climateOn()).isNull();
        assertThat(r.samples()).isEmpty();
    }

    @Test
    void unknownDriveIsNotFound() {
        when(driveRepository.findById(9L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.detail(9L, null, new TeslaPlaceMatcher(List.of())))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private static TeslaDrive drive(boolean observed) {
        return TeslaDrive.builder().id(7L).vin("VIN1").startedAt(START).endedAt(END)
                .startLatitude(50.1).startLongitude(8.7).endLatitude(50.8).endLongitude(8.77)
                .startAtHome(true).endAtHome(false).startOdometerKm(1000.0).endOdometerKm(1110.2)
                .distanceKm(110.2).startBattery(90).endBattery(51).startRangeKm(400.0).endRangeKm(247.0)
                .outsideTemp(-0.5).maxSpeedKmh(126.0).observed(observed).route("[[50.1,8.7],[50.8,8.77]]").build();
    }

    private static TeslaStatePoint point(LocalDateTime at, TeslaVehicleStateKind state, Double speed, Double inside,
                                         Double outside, Boolean climate) {
        return TeslaStatePoint.builder().vin("VIN1").recordedAt(at).state(state).speedKmh(speed)
                .insideTemp(inside).outsideTemp(outside).climateOn(climate).build();
    }
}
