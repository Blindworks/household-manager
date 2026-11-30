package com.household.manager.tesla.commandlog;

import com.household.manager.audit.AuditActor;
import com.household.manager.audit.AuditActorResolver;
import com.household.manager.model.entity.AuditActorType;
import com.household.manager.model.entity.Flow;
import com.household.manager.model.entity.TeslaCommandLogEntry;
import com.household.manager.repository.FlowRepository;
import com.household.manager.repository.TeslaCommandLogRepository;
import com.household.manager.tesla.TeslaCommand;
import com.household.manager.tesla.TeslaDestination;
import com.household.manager.tesla.TeslaSource;
import com.household.manager.tesla.climate.TeslaClimateAction;
import com.household.manager.tesla.climate.TeslaClimateCommand;
import com.household.manager.tesla.climate.TeslaSeat;
import com.household.manager.tesla.dto.TeslaCommandLogResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeslaCommandLogServiceTest {

    private static final String VIN = "5YJ3E7EB2NF000001";

    private final TeslaCommandLogRepository repository = mock(TeslaCommandLogRepository.class);
    private final AuditActorResolver actors = mock(AuditActorResolver.class);
    private final FlowRepository flows = mock(FlowRepository.class);
    private final TeslaCommandLogSettingsService settings = mock(TeslaCommandLogSettingsService.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-30T18:00:00Z"), ZoneId.of("Europe/Berlin"));

    private TeslaCommandLogService service;

    @BeforeEach
    void setUp() {
        service = new TeslaCommandLogService(repository, actors, flows, settings, clock);
        when(actors.currentActor()).thenReturn(AuditActor.flow(7));
    }

    @Test
    void recordsCommandWithActorDurationAndError() {
        service.record(TeslaCommandLogInfo.of(TeslaCommand.LOCK, null), VIN, TeslaSource.FLEET,
                clock.instant().minusMillis(1500), "Das Auto schläft");

        ArgumentCaptor<TeslaCommandLogEntry> captor = ArgumentCaptor.forClass(TeslaCommandLogEntry.class);
        verify(repository).save(captor.capture());
        TeslaCommandLogEntry entry = captor.getValue();
        assertThat(entry.getCommand()).isEqualTo("lock");
        assertThat(entry.getLabel()).isEqualTo("verriegeln");
        assertThat(entry.getSource()).isEqualTo("FLEET");
        assertThat(entry.getActor()).isEqualTo("FLOW:7");
        assertThat(entry.isSuccess()).isFalse();
        assertThat(entry.getErrorMessage()).isEqualTo("Das Auto schläft");
        assertThat(entry.getDurationMs()).isEqualTo(1500);
        assertThat(entry.getExecutedAt()).isEqualTo(LocalDateTime.of(2026, 11, 30, 18, 59, 58));
    }

    @Test
    void recordNeverThrows() {
        when(repository.save(any())).thenThrow(new IllegalStateException("db down"));

        service.record(TeslaCommandLogInfo.of(TeslaCommand.LOCK, null), VIN, TeslaSource.TESSIE, clock.instant(), null);
    }

    @Test
    void infoFormatsValuesClimateAndNavigation() {
        assertThat(TeslaCommandLogInfo.of(TeslaCommand.SET_SCHEDULED_CHARGING, 125).params()).isEqualTo("02:05");
        assertThat(TeslaCommandLogInfo.of(TeslaCommand.SET_CHARGING_AMPS, 16).params()).isEqualTo("16 A");
        TeslaCommandLogInfo climate = TeslaCommandLogInfo.of(new TeslaClimateCommand(
                TeslaClimateAction.SEAT_HEATER, TeslaSeat.FRONT_LEFT, 2, null, null, null, null));
        assertThat(climate.command()).isEqualTo("seat_heater");
        assertThat(climate.label()).isEqualTo("Sitzheizung");
        assertThat(climate.params()).isEqualTo("FRONT_LEFT=2");
        TeslaCommandLogInfo nav = TeslaCommandLogInfo.of(TeslaDestination.ofAddress("Marktplatz 1"));
        assertThat(nav.command()).isEqualTo("navigate");
        assertThat(nav.params()).isEqualTo("Marktplatz 1");
    }

    @Test
    void listResolvesFlowNames() {
        TeslaCommandLogEntry row = TeslaCommandLogEntry.builder().id(1L)
                .executedAt(LocalDateTime.of(2026, 11, 30, 7, 0)).vin(VIN).source("TESSIE")
                .command("start_climate").label("Klima an").actorType(AuditActorType.SYSTEM).actor("FLOW:7")
                .success(true).build();
        when(repository.findByExecutedAtGreaterThanEqualOrderByExecutedAtDescIdDesc(any(), any()))
                .thenReturn(List.of(row));
        when(repository.countByExecutedAtGreaterThanEqual(any())).thenReturn(1L);
        Flow flow = new Flow();
        flow.setId(7L);
        flow.setName("Morgens vorheizen");
        when(flows.findAllById(anyList())).thenReturn(List.of(flow));

        TeslaCommandLogResponse response = service.list(30, false, 200);

        assertThat(response.total()).isEqualTo(1);
        assertThat(response.entries()).singleElement().satisfies(e -> {
            assertThat(e.origin()).isEqualTo("FLOW");
            assertThat(e.originLabel()).isEqualTo("Flow „Morgens vorheizen“");
        });
    }

    @Test
    void originMapping() {
        assertThat(TeslaCommandLogService.origin(AuditActorType.USER, "bene", Map.of()).label()).isEqualTo("bene");
        assertThat(TeslaCommandLogService.origin(AuditActorType.TELEGRAM, "TELEGRAM:1", Map.of()).kind())
                .isEqualTo("TELEGRAM");
        assertThat(TeslaCommandLogService.origin(AuditActorType.SYSTEM, "FLOW:9", Map.of()).label())
                .isEqualTo("Flow 9");
        assertThat(TeslaCommandLogService.origin(AuditActorType.SYSTEM, "system", Map.of()).kind())
                .isEqualTo("SYSTEM");
    }

    @Test
    void listRejectsInvalidRange() {
        assertThatThrownBy(() -> service.list(0, false, 10)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.list(30, false, 501)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void purgeUsesRetentionFromSettings() {
        when(settings.retentionDays()).thenReturn(90);

        service.purgeOld();

        verify(repository).deleteByExecutedAtBefore(LocalDateTime.of(2026, 9, 1, 19, 0));
    }
}
