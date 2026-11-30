package com.household.manager.tesla.activity;

import com.household.manager.model.entity.TeslaCharge;
import com.household.manager.model.entity.TeslaDrive;
import com.household.manager.model.entity.TeslaIdle;
import com.household.manager.repository.TeslaChargeRepository;
import com.household.manager.repository.TeslaDriveRepository;
import com.household.manager.repository.TeslaIdleRepository;
import com.household.manager.tesla.dto.TeslaActivityResponse;
import com.household.manager.tesla.dto.TeslaIdlesResponse;
import com.household.manager.tesla.idle.TeslaIdleService;
import org.junit.jupiter.api.Test;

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
import static org.mockito.Mockito.when;

class TeslaActivityServiceTest {

    private static final String VIN = "5YJ3E7EB0KF000001";
    /** 12:00 local time. */
    private static final Instant NOW = Instant.parse("2026-11-30T11:00:00Z");
    private static final LocalDateTime LOCAL_NOW = LocalDateTime.of(2026, 11, 30, 12, 0);

    private final TeslaDriveRepository drives = mock(TeslaDriveRepository.class);
    private final TeslaChargeRepository charges = mock(TeslaChargeRepository.class);
    private final TeslaIdleRepository idles = mock(TeslaIdleRepository.class);
    private final TeslaIdleService idleService = mock(TeslaIdleService.class);
    private final TeslaActivityService service = new TeslaActivityService(drives, charges, idles, idleService,
            Clock.fixed(NOW, ZoneId.of("Europe/Berlin")));

    @Test
    void combinesTheRecordedItemsWithTotals() {
        when(idles.findByVinAndStartedAtLessThanAndEndedAtGreaterThanOrderByStartedAtAsc(eq(VIN), any(), any()))
                .thenReturn(List.of(TeslaIdle.builder().id(3L).startedAt(LOCAL_NOW.minusHours(30))
                        .endedAt(LOCAL_NOW.minusHours(6)).startBattery(80).endBattery(76).build()));
        when(drives.findByVinAndStartedAtLessThanAndEndedAtGreaterThanOrderByStartedAtAsc(eq(VIN), any(), any()))
                .thenReturn(List.of(TeslaDrive.builder().id(1L).startedAt(LOCAL_NOW.minusHours(6))
                        .endedAt(LOCAL_NOW.minusHours(5)).distanceKm(42.25).startBattery(76).endBattery(66).build()));
        when(charges.findByVinAndStartedAtLessThanAndEndedAtGreaterThanOrderByStartedAtAsc(eq(VIN), any(), any()))
                .thenReturn(List.of(TeslaCharge.builder().id(2L).startedAt(LOCAL_NOW.minusHours(5))
                        .endedAt(LOCAL_NOW.minusHours(3)).energyAddedKwh(11.0).startBattery(66).endBattery(80)
                        .build()));
        when(idleService.running(VIN)).thenReturn(Optional.empty());

        TeslaActivityResponse response = service.activity(VIN, 24);

        assertThat(response.from()).isEqualTo(LOCAL_NOW.minusHours(24));
        assertThat(response.segments()).extracting(TeslaActivityResponse.Segment::kind).containsExactly(
                TeslaActivityKind.PARKED, TeslaActivityKind.DRIVING, TeslaActivityKind.CHARGING,
                TeslaActivityKind.UNKNOWN);
        assertThat(response.totals()).extracting(TeslaActivityResponse.Total::minutes)
                .containsExactly(60L, 120L, 18 * 60L, 3 * 60L);
        assertThat(response.distanceKm()).isEqualTo(42.3);
        assertThat(response.energyAddedKwh()).isEqualTo(11.0);
        // The parking start lies before the window, so only its end counts as a battery point.
        assertThat(response.battery()).extracting(TeslaActivityResponse.BatteryPoint::battery)
                .containsExactly(76, 66, 80);
    }

    @Test
    void theRunningParkingPeriodReachesUntilNow() {
        when(idleService.running(VIN)).thenReturn(Optional.of(runningIdle(LOCAL_NOW.minusMinutes(10))));

        TeslaActivityResponse response = service.activity(VIN, 24);

        TeslaActivityResponse.Segment last = response.segments().get(response.segments().size() - 1);
        assertThat(last.kind()).isEqualTo(TeslaActivityKind.PARKED);
        assertThat(last.ongoing()).isTrue();
        assertThat(last.endedAt()).isEqualTo(LOCAL_NOW);
    }

    @Test
    void aStaleRunningPeriodIsNotExtended() {
        when(idleService.running(VIN)).thenReturn(Optional.of(runningIdle(LOCAL_NOW.minusHours(13))));

        TeslaActivityResponse response = service.activity(VIN, 24);

        TeslaActivityResponse.Segment last = response.segments().get(response.segments().size() - 1);
        assertThat(last.kind()).isEqualTo(TeslaActivityKind.UNKNOWN);
    }

    @Test
    void rejectsAnInvalidWindow() {
        assertThatThrownBy(() -> service.activity(VIN, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.activity(VIN, TeslaActivityService.MAX_HOURS + 1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static TeslaIdlesResponse.Idle runningIdle(LocalDateTime lastSeen) {
        return new TeslaIdlesResponse.Idle(null, true, LOCAL_NOW.minusHours(20), lastSeen, lastSeen, 0, null, null,
                true, 70, 69, 1, null, null, null, null, 0, false, false, false, null, 3, null);
    }
}
