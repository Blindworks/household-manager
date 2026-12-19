package com.household.manager.tesla.charge;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import com.household.manager.model.entity.TeslaCharge;
import com.household.manager.model.entity.TeslaStatePoint;
import com.household.manager.repository.TeslaChargeRepository;
import com.household.manager.repository.TeslaStatePointRepository;
import com.household.manager.tesla.TeslaChargeDetails;
import com.household.manager.tesla.TeslaVehicleRefreshedEvent;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.dto.TeslaChargesResponse;
import com.household.manager.tesla.state.TeslaVehicleStateKind;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeslaChargeServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-30T18:00:00Z");
    private final TeslaChargeRepository repository = mock(TeslaChargeRepository.class);
    private final Clock clock = Clock.fixed(NOW, ZoneId.of("Europe/Berlin"));
    private final TeslaStatePointRepository statePoints = mock(TeslaStatePointRepository.class);
    private final TeslaChargeService service = new TeslaChargeService(repository, statePoints, new JsonMapper(), clock);

    @Test
    void aSessionRunningDuringARestartKeepsItsRealStart() {
        // Before the restart: plugged in at 70 %, charging from 06:51 UTC (07:51 local) at 72 %.
        when(statePoints.findByVinAndRecordedAtGreaterThanEqualAndRecordedAtLessThanEqualOrderByRecordedAtAscIdAsc(
                eq("VIN"), any(), any())).thenReturn(List.of(
                        stored(LocalDateTime.of(2026, 11, 30, 7, 45), "Stopped", 70, null, "{}"),
                        stored(LocalDateTime.of(2026, 11, 30, 7, 51), "Charging", 72,
                                LocalDateTime.of(2026, 11, 30, 7, 50, 30), "{\"charge\":{\"energyAddedKwh\":0.4}}"),
                        stored(LocalDateTime.of(2026, 11, 30, 8, 30), "Charging", 80, null,
                                "{\"charge\":{\"energyAddedKwh\":8.1,\"fastChargerPresent\":false}}")));

        service.onRefreshed(new TeslaVehicleRefreshedEvent(state("Charging", 85, 11.0, 20.0, 0), true));
        service.onRefreshed(new TeslaVehicleRefreshedEvent(state("Complete", 100, null, 33.4, 60), true));

        ArgumentCaptor<TeslaCharge> saved = ArgumentCaptor.forClass(TeslaCharge.class);
        verify(repository).save(saved.capture());
        TeslaCharge charge = saved.getValue();
        assertThat(charge.getStartedAt()).isEqualTo(LocalDateTime.of(2026, 11, 30, 7, 50, 30));
        assertThat(charge.getStartBattery()).isEqualTo(70);
        assertThat(charge.getEndBattery()).isEqualTo(100);
        assertThat(charge.getEnergyAddedKwh()).isEqualTo(33.4);
        assertThat(charge.getFastCharger()).isFalse();
        assertThat(charge.getPolls()).isEqualTo(3);
    }

    @Test
    void theReplayRunsOnlyOnceAndDiscardsSessionsFinishedBeforeTheRestart() {
        when(statePoints.findByVinAndRecordedAtGreaterThanEqualAndRecordedAtLessThanEqualOrderByRecordedAtAscIdAsc(
                eq("VIN"), any(), any())).thenReturn(List.of(
                        stored(LocalDateTime.of(2026, 11, 30, 7, 0), "Charging", 50, null,
                                "{\"charge\":{\"energyAddedKwh\":5.0}}"),
                        stored(LocalDateTime.of(2026, 11, 30, 8, 0), "Complete", 80, null,
                                "{\"charge\":{\"energyAddedKwh\":20.0}}")));

        service.onRefreshed(new TeslaVehicleRefreshedEvent(state("Complete", 80, null, 20.0, 0), true));
        service.onRefreshed(new TeslaVehicleRefreshedEvent(state("Complete", 80, null, 20.0, 5), true));

        verify(repository, org.mockito.Mockito.never()).save(any());
        verify(statePoints, org.mockito.Mockito.times(1))
                .findByVinAndRecordedAtGreaterThanEqualAndRecordedAtLessThanEqualOrderByRecordedAtAscIdAsc(
                        eq("VIN"), any(), any());
    }

    @Test
    void storesAFinishedSessionInLocalTime() {
        service.onRefreshed(new TeslaVehicleRefreshedEvent(state("Charging", 50, 11.04, 2.004, 0), true));
        service.onRefreshed(new TeslaVehicleRefreshedEvent(state("Complete", 80, null, 22.456, 60), true));

        ArgumentCaptor<TeslaCharge> saved = ArgumentCaptor.forClass(TeslaCharge.class);
        verify(repository).save(saved.capture());
        TeslaCharge charge = saved.getValue();
        assertThat(charge.getStartedAt()).isEqualTo(LocalDateTime.of(2026, 11, 30, 19, 0));
        assertThat(charge.getEndedAt()).isEqualTo(LocalDateTime.of(2026, 11, 30, 20, 0));
        assertThat(charge.getEnergyAddedKwh()).isEqualTo(22.46);
        assertThat(charge.getMaxPowerKw()).isEqualTo(11.0);
        assertThat(charge.getAtHome()).isTrue();
        assertThat(charge.getCurve()).isEqualTo("[[1796061600,50,11.04]]");
    }

    @Test
    void aRepositoryErrorDoesNotEscape() {
        when(repository.save(any())).thenThrow(new RuntimeException("db down"));
        service.onRefreshed(new TeslaVehicleRefreshedEvent(state("Charging", 50, 11.0, 2.0, 0), true));
        service.onRefreshed(new TeslaVehicleRefreshedEvent(state("Complete", 60, null, 8.0, 30), true));
        verify(repository).save(any());
    }

    @Test
    void listsSessionsWithTotalsAndKmSinceTheLastCharge() {
        TeslaCharge newer = row(2L, LocalDateTime.of(2026, 11, 29, 18, 0), 1100.0, 30.0);
        TeslaCharge older = row(1L, LocalDateTime.of(2026, 11, 20, 18, 0), 1000.0, 10.0);
        when(repository.findByVinAndStartedAtGreaterThanEqualOrderByStartedAtDesc(eq("VIN"), any()))
                .thenReturn(List.of(newer, older));
        when(repository.findFirstByVinAndStartedAtBeforeOrderByStartedAtDesc(eq("VIN"), any()))
                .thenReturn(Optional.empty());

        TeslaChargesResponse response = service.charges("VIN", 30);

        assertThat(response.count()).isEqualTo(2);
        assertThat(response.totalEnergyKwh()).isEqualTo(40.0);
        assertThat(response.charges().get(0).kmSinceLastCharge()).isEqualTo(100.0);
        assertThat(response.charges().get(0).batteryAdded()).isEqualTo(30);
        assertThat(response.charges().get(0).durationMinutes()).isEqualTo(90);
        assertThat(response.charges().get(1).kmSinceLastCharge()).isNull();
    }

    @Test
    void rejectsAPeriodOutOfRange() {
        assertThatThrownBy(() -> service.charges("VIN", 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.charges("VIN", 366)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theRunningSessionIsAnUnsavedRowWithIdZero() {
        service.onRefreshed(new TeslaVehicleRefreshedEvent(state("Charging", 60, 11.0, 5.0, 0), true));
        service.onRefreshed(new TeslaVehicleRefreshedEvent(state("Charging", 70, 11.0, 12.0, 30), true));

        TeslaCharge running = service.running("VIN").orElseThrow();
        assertThat(running.getId()).isEqualTo(TeslaChargeService.CURRENT_ID);
        assertThat(running.getStartBattery()).isEqualTo(60);
        assertThat(running.getEndBattery()).isEqualTo(70);
        assertThat(running.getEnergyAddedKwh()).isEqualTo(12.0);
        assertThat(running.getCurve()).isNotBlank();
        verify(repository, never()).save(any());

        service.onRefreshed(new TeslaVehicleRefreshedEvent(state("Complete", 75, null, 15.0, 45), true));
        assertThat(service.running("VIN")).isEmpty();
    }

    private static TeslaCharge row(long id, LocalDateTime start, double odometer, double energy) {
        return TeslaCharge.builder().id(id).vin("VIN").startedAt(start).endedAt(start.plusMinutes(90))
                .odometerKm(odometer).startBattery(50).endBattery(80).energyAddedKwh(energy).polls(4).build();
    }

    private static TeslaStatePoint stored(LocalDateTime recordedAt, String chargingState, int battery,
                                          LocalDateTime measuredAt, String snapshot) {
        return TeslaStatePoint.builder().vin("VIN").recordedAt(recordedAt).measuredAt(measuredAt)
                .state(TeslaVehicleStateKind.ONLINE).chargingState(chargingState).pluggedIn(true)
                .batteryLevel(battery).latitude(50.18).longitude(8.73).snapshot(snapshot).build();
    }

    private static TeslaVehicleSnapshot state(String chargingState, int battery, Double power, Double energy, int minutes) {
        return TeslaVehicleSnapshot.builder()
                .vin("VIN").chargingState(chargingState).pluggedIn(true).batteryLevel(battery).chargerPowerKw(power)
                .charge(TeslaChargeDetails.builder().energyAddedKwh(energy).build())
                .latitude(50.18).longitude(8.73).measuredAt(NOW.plusSeconds(minutes * 60L)).build();
    }
}
