package com.household.manager.washerdryer;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import com.household.manager.entitystate.EntityStateService;
import com.household.manager.entitystate.mapper.EntityStateResponseMapper;
import com.household.manager.model.entity.EntityState;
import com.household.manager.systemlog.SystemJobMonitor;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WasherDryerDetectorTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 2, 13, 0);
    private static final String POWER = WasherDryerSettings.DEFAULT_POWER_ENTITY_ID;

    private final WasherDryerSettingsService settingsService = mock(WasherDryerSettingsService.class);
    private final EntityStateService entities = mock(EntityStateService.class);
    private final EntityStateResponseMapper mapper = mock(EntityStateResponseMapper.class);
    private final WasherDryerEntityReporter reporter = mock(WasherDryerEntityReporter.class);
    private final WashCounterService washCounter = mock(WashCounterService.class);
    private final SystemJobMonitor jobMonitor = mock(SystemJobMonitor.class);
    private final Clock clock = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
    private final WasherDryerDetector detector =
            new WasherDryerDetector(settingsService, entities, mapper, reporter, washCounter, jobMonitor, clock);

    @Test
    void dryerReadingIsReportedAsDryer() {
        when(settingsService.current()).thenReturn(WasherDryerSettings.defaults());
        when(entities.getByEntityId(POWER)).thenReturn(Optional.of(power("2900", NOW.minusSeconds(30), "{}")));
        when(mapper.parseAttributes(any())).thenReturn(java.util.Map.of());

        detector.tick();

        assertThat(detector.current().mode()).isEqualTo(MachineMode.DRYER);
        assertThat(detector.isDryerRunOrJustFinished()).isTrue();
        verify(reporter).report(any(), eq(POWER));
    }

    @Test
    void staleReadingChangesNothingButReportsOnce() {
        when(settingsService.current()).thenReturn(WasherDryerSettings.defaults());
        when(entities.getByEntityId(POWER)).thenReturn(Optional.of(power("2900", NOW.minusMinutes(10), "{}")));
        when(mapper.parseAttributes(any())).thenReturn(java.util.Map.of());

        detector.tick();
        detector.tick();

        assertThat(detector.current().mode()).isEqualTo(MachineMode.OFF);
        verify(reporter, times(1)).report(any(), any());
    }

    @Test
    void unreachablePlugChangesNothing() {
        when(settingsService.current()).thenReturn(WasherDryerSettings.defaults());
        EntityState plug = power("2900", NOW, "{\"reachable\":false}");
        when(entities.getByEntityId(POWER)).thenReturn(Optional.of(plug));
        when(mapper.parseAttributes("{\"reachable\":false}")).thenReturn(java.util.Map.of("reachable", false));

        detector.tick();

        assertThat(detector.current().mode()).isEqualTo(MachineMode.OFF);
    }

    @Test
    void runIsRestoredAfterRestart() throws Exception {
        when(settingsService.current()).thenReturn(WasherDryerSettings.defaults());
        String attributes = "{\"runningSince\":\"2026-12-02T08:35:00\",\"lastFinished\":\"dryer\"}";
        EntityState own = new EntityState();
        own.setState("washer");
        own.setAttributes(attributes);
        when(entities.getByEntityId(WasherDryerEntityReporter.SENSOR_ENTITY_ID)).thenReturn(Optional.of(own));
        when(entities.getByEntityId(POWER)).thenReturn(Optional.of(power("80", NOW, "{}")));
        when(mapper.parseAttributes(attributes)).thenReturn(new JsonMapper().readValue(attributes, java.util.Map.class));
        when(mapper.parseAttributes("{}")).thenReturn(java.util.Map.of());

        detector.tick();

        ArgumentCaptor<WasherDryerState> captor = ArgumentCaptor.forClass(WasherDryerState.class);
        verify(reporter).report(captor.capture(), eq(POWER));
        assertThat(captor.getValue().mode()).isEqualTo(MachineMode.WASHER);
        assertThat(captor.getValue().runningSince()).isEqualTo(LocalDateTime.of(2026, 12, 2, 8, 35));
        assertThat(captor.getValue().lastFinished()).isEqualTo(MachineMode.DRYER);
        verify(washCounter).onDetectionStep(any(), eq(captor.getValue()));
        verify(washCounter).reportCurrent();
    }

    @Test
    void disabledReportsInactiveAndDoesNothing() {
        WasherDryerSettings d = WasherDryerSettings.defaults();
        when(settingsService.current()).thenReturn(new WasherDryerSettings(false, d.powerEntityId(), d.startWatts(),
                d.dryerWatts(), d.offWatts(), d.offMinutes(), d.classifyMinutes()));

        detector.tick();

        verify(jobMonitor).reportInactive(any());
        verify(reporter, never()).report(any(), any());
    }

    private static EntityState power(String state, LocalDateTime updated, String attributes) {
        EntityState entity = new EntityState();
        entity.setEntityId(POWER);
        entity.setState(state);
        entity.setLastUpdated(updated);
        entity.setAttributes(attributes);
        return entity;
    }
}
