package com.household.manager.tesla.idle;

import com.household.manager.model.entity.TeslaIdle;
import com.household.manager.repository.TeslaIdleRepository;
import com.household.manager.tesla.TeslaVehicleRefreshedEvent;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.dto.TeslaIdlesResponse;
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

class TeslaIdleServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-30T18:00:00Z");
    private final TeslaIdleRepository repository = mock(TeslaIdleRepository.class);
    private final Clock clock = Clock.fixed(NOW, ZoneId.of("Europe/Berlin"));
    private final TeslaIdleService service = new TeslaIdleService(repository, clock);

    @Test
    void storesAFinishedPeriodInLocalTime() {
        service.onRefreshed(event(state("P", 80, 300.0, true, 0)));
        service.onRefreshed(event(state("P", 78, 292.0, false, 120)));
        service.onRefreshed(event(state("D", 77, 290.0, false, 135)));

        ArgumentCaptor<TeslaIdle> saved = ArgumentCaptor.forClass(TeslaIdle.class);
        verify(repository).save(saved.capture());
        TeslaIdle idle = saved.getValue();
        assertThat(idle.getStartedAt()).isEqualTo(LocalDateTime.of(2026, 11, 30, 19, 0));
        assertThat(idle.getEndedAt()).isEqualTo(LocalDateTime.of(2026, 11, 30, 21, 0));
        assertThat(idle.getStartBattery()).isEqualTo(80);
        assertThat(idle.getEndBattery()).isEqualTo(78);
        assertThat(idle.isSentryUsed()).isTrue();
        assertThat(idle.getAtHome()).isTrue();
    }

    @Test
    void aRepositoryErrorDoesNotEscape() {
        when(repository.save(any())).thenThrow(new RuntimeException("db down"));
        service.onRefreshed(event(state("P", 80, 300.0, false, 0)));
        service.onRefreshed(event(state("P", 80, 300.0, false, 60)));
        service.onRefreshed(event(state("D", 80, 300.0, false, 75)));
        verify(repository).save(any());
    }

    @Test
    void listsPeriodsWithLossRateAndTheRunningPeriod() {
        LocalDateTime start = LocalDateTime.of(2026, 11, 28, 18, 0);
        TeslaIdle row = TeslaIdle.builder().id(1L).vin("VIN").startedAt(start).endedAt(start.plusHours(24))
                .measuredUntil(start.plusHours(12)).startBattery(80).endBattery(77).startRangeKm(300.0)
                .endRangeKm(288.5).asleepMinutes(720).polls(10).build();
        when(repository.findByVinAndStartedAtGreaterThanEqualOrderByStartedAtDesc(eq("VIN"), any()))
                .thenReturn(List.of(row));
        service.onRefreshed(event(state("P", 70, 250.0, false, -60)));

        TeslaIdlesResponse response = service.idles("VIN", 30);

        assertThat(response.count()).isEqualTo(1);
        assertThat(response.totalBatteryLost()).isEqualTo(3);
        assertThat(response.totalRangeLostKm()).isEqualTo(11.5);
        TeslaIdlesResponse.Idle idle = response.idles().get(0);
        assertThat(idle.durationMinutes()).isEqualTo(24 * 60);
        assertThat(idle.lossPerDay()).isEqualTo(6.0);
        assertThat(idle.asleepPercent()).isEqualTo(50);
        assertThat(response.current()).isNotNull();
        assertThat(response.current().ongoing()).isTrue();
        assertThat(response.current().id()).isNull();
    }

    @Test
    void rejectsAPeriodOutOfRange() {
        assertThatThrownBy(() -> service.idles("VIN", 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.idles("VIN", 366)).isInstanceOf(IllegalArgumentException.class);
    }

    private static TeslaVehicleRefreshedEvent event(TeslaVehicleSnapshot snapshot) {
        return new TeslaVehicleRefreshedEvent(snapshot, true);
    }

    private static TeslaVehicleSnapshot state(String gear, int battery, double range, boolean sentry, int minutes) {
        return TeslaVehicleSnapshot.builder()
                .vin("VIN").shiftState(gear).batteryLevel(battery).rangeKm(range).sentryMode(sentry)
                .odometerKm(1000.0).latitude(50.18).longitude(8.73).measuredAt(NOW.plusSeconds(minutes * 60L)).build();
    }
}
