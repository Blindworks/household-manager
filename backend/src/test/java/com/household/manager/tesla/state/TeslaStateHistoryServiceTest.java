package com.household.manager.tesla.state;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import com.household.manager.model.entity.TeslaStatePoint;
import com.household.manager.repository.TeslaStatePointRepository;
import com.household.manager.tesla.TeslaVehicleAsleepEvent;
import com.household.manager.tesla.TeslaVehicleRefreshedEvent;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.dto.TeslaStatesResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeslaStateHistoryServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-30T18:00:00Z");
    private static final LocalDateTime LOCAL_NOW = LocalDateTime.of(2026, 11, 30, 19, 0);
    private final TeslaStatePointRepository repository = mock(TeslaStatePointRepository.class);
    private final Clock clock = Clock.fixed(NOW, ZoneId.of("Europe/Berlin"));
    private final TeslaStateHistoryService service = new TeslaStateHistoryService(repository, clock,
            JsonMapper.builder()
                    .findAndAddModules()
                    .build());

    @Test
    void storesEveryReadWithStateAndValuesInLocalTime() {
        TeslaVehicleSnapshot vehicle = TeslaVehicleSnapshot.builder().vin("VIN").vehicleState("online")
                .shiftState("D").batteryLevel(80).rangeKm(320.0).insideTemp(21.0).outsideTemp(4.5)
                .odometerKm(12345.6).speedKmh(50.0).build();

        service.onRefreshed(new TeslaVehicleRefreshedEvent(vehicle, false));

        ArgumentCaptor<TeslaStatePoint> saved = ArgumentCaptor.forClass(TeslaStatePoint.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getState()).isEqualTo(TeslaVehicleStateKind.DRIVING);
        assertThat(saved.getValue().getRecordedAt()).isEqualTo(LOCAL_NOW);
        assertThat(saved.getValue().getBatteryLevel()).isEqualTo(80);
        assertThat(saved.getValue().getOdometerKm()).isEqualTo(12345.6);
    }

    @Test
    void storesTheAnalysisColumnsAndTheCompleteReadAsJson() {
        TeslaVehicleSnapshot vehicle = TeslaVehicleSnapshot.builder().vin("VIN").vehicleState("online")
                .chargingState("Charging").chargeLimit(80).pluggedIn(true).locked(true).sentryMode(false)
                .climateOn(true).latitude(50.19).longitude(8.73).heading(90).softwareVersion("2026.38.4")
                .measuredAt(NOW.minusSeconds(60)).batteryLevel(55).build();

        service.onRefreshed(new TeslaVehicleRefreshedEvent(vehicle, true));

        ArgumentCaptor<TeslaStatePoint> saved = ArgumentCaptor.forClass(TeslaStatePoint.class);
        verify(repository).save(saved.capture());
        TeslaStatePoint point = saved.getValue();
        assertThat(point.getChargingState()).isEqualTo("Charging");
        assertThat(point.getChargeLimit()).isEqualTo(80);
        assertThat(point.getPluggedIn()).isTrue();
        assertThat(point.getLocked()).isTrue();
        assertThat(point.getSentryMode()).isFalse();
        assertThat(point.getClimateOn()).isTrue();
        assertThat(point.getLatitude()).isEqualTo(50.19);
        assertThat(point.getHeading()).isEqualTo(90);
        assertThat(point.getAtHome()).isTrue();
        assertThat(point.getSoftwareVersion()).isEqualTo("2026.38.4");
        assertThat(point.getMeasuredAt()).isEqualTo(LOCAL_NOW.minusMinutes(1));
        assertThat(point.getSnapshot()).contains("\"batteryLevel\":55").contains("\"chargingState\":\"Charging\"")
                .doesNotContain("null");
    }

    @Test
    void anAsleepAnswerIsStoredWithoutValues() {
        service.onAsleep(new TeslaVehicleAsleepEvent("VIN", NOW));

        ArgumentCaptor<TeslaStatePoint> saved = ArgumentCaptor.forClass(TeslaStatePoint.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getState()).isEqualTo(TeslaVehicleStateKind.ASLEEP);
        assertThat(saved.getValue().getBatteryLevel()).isNull();
    }

    @Test
    void aRepositoryErrorDoesNotEscape() {
        when(repository.save(any())).thenThrow(new RuntimeException("db down"));
        service.onAsleep(new TeslaVehicleAsleepEvent("VIN", NOW));
    }

    @Test
    void stateOfASnapshotFollowsTheOnlyRule() {
        assertThat(TeslaVehicleStateKind.of(snapshot("asleep", "D", "Charging"))).isEqualTo(TeslaVehicleStateKind.ASLEEP);
        assertThat(TeslaVehicleStateKind.of(snapshot("offline", null, null))).isEqualTo(TeslaVehicleStateKind.OFFLINE);
        assertThat(TeslaVehicleStateKind.of(snapshot("online", "R", "Charging"))).isEqualTo(TeslaVehicleStateKind.DRIVING);
        assertThat(TeslaVehicleStateKind.of(snapshot("online", "P", "Charging"))).isEqualTo(TeslaVehicleStateKind.CHARGING);
        assertThat(TeslaVehicleStateKind.of(snapshot("online", null, "Complete"))).isEqualTo(TeslaVehicleStateKind.ONLINE);
    }

    @Test
    void historyBuildsTotalsAndPointsFromTheStoredReads() {
        LocalDateTime from = LOCAL_NOW.minusHours(1);
        when(repository.findTopByVinAndRecordedAtLessThanOrderByRecordedAtDescIdDesc("VIN", from))
                .thenReturn(Optional.of(read(from.minusMinutes(5), TeslaVehicleStateKind.ONLINE, 70)));
        when(repository.findByVinAndRecordedAtGreaterThanEqualAndRecordedAtLessThanEqualOrderByRecordedAtAscIdAsc(
                eq("VIN"), eq(from), eq(LOCAL_NOW)))
                .thenReturn(List.of(read(from.plusMinutes(30), TeslaVehicleStateKind.ASLEEP, null)));

        TeslaStatesResponse response = service.history("VIN", 1, Duration.ofMinutes(15));

        assertThat(response.maxGapMinutes()).isEqualTo(35);
        assertThat(response.totals()).extracting(TeslaStatesResponse.Total::kind)
                .containsExactly(TeslaVehicleStateKind.ONLINE, TeslaVehicleStateKind.ASLEEP);
        assertThat(response.totals()).extracting(TeslaStatesResponse.Total::minutes).containsExactly(30L, 30L);
        assertThat(response.points()).hasSize(1);
    }

    @Test
    void longWindowsAreAveragedIntoAtMostFiveHundredPoints() {
        List<TeslaStatePoint> reads = new ArrayList<>();
        for (int i = 0; i < 1200; i++) {
            reads.add(read(LOCAL_NOW.minusMinutes(1200 - i), TeslaVehicleStateKind.ONLINE, 50 + (i % 2)));
        }
        List<TeslaStatesResponse.Point> points = TeslaStateHistoryService.points(reads);

        assertThat(points).hasSizeLessThanOrEqualTo(TeslaStateHistoryService.MAX_POINTS);
        assertThat(points).hasSize(400);
        assertThat(points.get(0).batteryLevel()).isEqualTo(50);
    }

    @Test
    void maxGapIsTwicePollIntervalPlusFiveMinutesButAtLeastTwenty() {
        assertThat(TeslaStateHistoryService.maxGap(Duration.ofMinutes(1))).isEqualTo(Duration.ofMinutes(20));
        assertThat(TeslaStateHistoryService.maxGap(Duration.ofMinutes(15))).isEqualTo(Duration.ofMinutes(35));
    }

    @Test
    void rejectsAWindowOutsideTheLimits() {
        assertThatThrownBy(() -> service.history("VIN", 0, Duration.ofMinutes(15)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static TeslaVehicleSnapshot snapshot(String state, String gear, String charging) {
        return TeslaVehicleSnapshot.builder().vin("VIN").vehicleState(state).shiftState(gear)
                .chargingState(charging).build();
    }

    private static TeslaStatePoint read(LocalDateTime at, TeslaVehicleStateKind state, Integer battery) {
        return TeslaStatePoint.builder().vin("VIN").recordedAt(at).state(state).batteryLevel(battery).build();
    }
}
