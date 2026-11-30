package com.household.manager.tesla.sentry;

import com.household.manager.model.entity.TeslaSentry;
import com.household.manager.repository.TeslaSentryRepository;
import com.household.manager.tesla.TeslaVehicleAsleepEvent;
import com.household.manager.tesla.TeslaVehicleRefreshedEvent;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.dto.TeslaSentryResponse;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeslaSentryServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-30T18:00:00Z");
    private final TeslaSentryRepository repository = mock(TeslaSentryRepository.class);
    private final Clock clock = Clock.fixed(NOW, ZoneId.of("Europe/Berlin"));
    private final TeslaSentryService service = new TeslaSentryService(repository, clock);

    @Test
    void storesAFinishedPeriodInLocalTime() {
        service.onRefreshed(event(state(true, 80, 300.0, 0)));
        service.onRefreshed(event(state(true, 78, 292.0, 120)));
        service.onRefreshed(event(state(false, 78, 292.0, 135)));

        ArgumentCaptor<TeslaSentry> saved = ArgumentCaptor.forClass(TeslaSentry.class);
        verify(repository).save(saved.capture());
        TeslaSentry sentry = saved.getValue();
        assertThat(sentry.getStartedAt()).isEqualTo(LocalDateTime.of(2026, 11, 30, 19, 0));
        assertThat(sentry.getLastOnAt()).isEqualTo(LocalDateTime.of(2026, 11, 30, 21, 0));
        assertThat(sentry.getEndedAt()).isEqualTo(LocalDateTime.of(2026, 11, 30, 21, 15));
        assertThat(sentry.getStartBattery()).isEqualTo(80);
        assertThat(sentry.getEndBattery()).isEqualTo(78);
        assertThat(sentry.getAtHome()).isTrue();
        assertThat(sentry.getPolls()).isEqualTo(2);
    }

    @Test
    void anAsleepAnswerStoresThePeriod() {
        service.onRefreshed(event(state(true, 80, 300.0, 0)));
        service.onAsleep(new TeslaVehicleAsleepEvent("VIN", NOW.plusSeconds(30 * 60)));
        verify(repository).save(any());
    }

    @Test
    void aRepositoryErrorDoesNotEscape() {
        when(repository.save(any())).thenThrow(new RuntimeException("db down"));
        service.onRefreshed(event(state(true, 80, 300.0, 0)));
        service.onRefreshed(event(state(false, 80, 300.0, 15)));
        verify(repository).save(any());
    }

    @Test
    void listsPeriodsWithUseRateHomeAwayAndTheRunningPeriod() {
        LocalDateTime start = LocalDateTime.of(2026, 11, 28, 18, 0);
        TeslaSentry home = TeslaSentry.builder().id(1L).vin("VIN").startedAt(start).endedAt(start.plusHours(4))
                .lastOnAt(start.plusHours(4)).atHome(true).startBattery(80).endBattery(76).startRangeKm(300.0)
                .endRangeKm(285.5).polls(5).build();
        TeslaSentry away = TeslaSentry.builder().id(2L).vin("VIN").startedAt(start.minusDays(1))
                .endedAt(start.minusDays(1).plusMinutes(30)).lastOnAt(start.minusDays(1).plusMinutes(15))
                .atHome(false).startBattery(60).endBattery(60).polls(2).build();
        when(repository.findByVinAndStartedAtGreaterThanEqualOrderByStartedAtDesc(eq("VIN"), any()))
                .thenReturn(List.of(home, away));
        service.onRefreshed(event(state(true, 70, 250.0, -60)));

        TeslaSentryResponse response = service.sessions("VIN", 30);

        assertThat(response.count()).isEqualTo(2);
        assertThat(response.totalMinutes()).isEqualTo(4 * 60 + 30);
        assertThat(response.homeMinutes()).isEqualTo(4 * 60);
        assertThat(response.awayMinutes()).isEqualTo(30);
        assertThat(response.totalBatteryUsed()).isEqualTo(4);
        TeslaSentryResponse.Session first = response.sessions().get(0);
        assertThat(first.usePerHour()).isEqualTo(1.0);
        assertThat(first.rangeUsedKm()).isEqualTo(14.5);
        assertThat(response.sessions().get(1).usePerHour()).isNull();
        assertThat(response.current()).isNotNull();
        assertThat(response.current().ongoing()).isTrue();
        assertThat(response.current().id()).isNull();
    }

    @Test
    void rejectsAPeriodOutOfRange() {
        assertThatThrownBy(() -> service.sessions("VIN", 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.sessions("VIN", 366)).isInstanceOf(IllegalArgumentException.class);
    }

    private static TeslaVehicleRefreshedEvent event(TeslaVehicleSnapshot snapshot) {
        return new TeslaVehicleRefreshedEvent(snapshot, true);
    }

    private static TeslaVehicleSnapshot state(boolean sentry, int battery, double range, int minutes) {
        return TeslaVehicleSnapshot.builder()
                .vin("VIN").shiftState("P").batteryLevel(battery).rangeKm(range).sentryMode(sentry)
                .odometerKm(1000.0).latitude(50.18).longitude(8.73).measuredAt(NOW.plusSeconds(minutes * 60L)).build();
    }
}
