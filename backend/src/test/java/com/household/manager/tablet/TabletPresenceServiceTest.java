package com.household.manager.tablet;

import com.household.manager.entitystate.EntityStateService;
import com.household.manager.entitystate.mapper.EntityStateResponseMapper;
import com.household.manager.entitystate.EntityStateUpdate;
import com.household.manager.entitystate.EntitySource;
import com.household.manager.model.entity.EntityState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TabletPresenceServiceTest {

    /** Testuhr, die sich manuell vorstellen lässt. */
    static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-07-18T10:00:00Z");

        void advanceSeconds(long seconds) {
            now = now.plusSeconds(seconds);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    @Mock
    private EntityStateService entityStateService;

    @Mock
    private EntityStateResponseMapper responseMapper;

    private final MutableClock clock = new MutableClock();
    private TabletPresenceService service;

    @BeforeEach
    void setUp() {
        service = new TabletPresenceService(entityStateService, responseMapper, clock);
    }

    private EntityStateUpdate lastReportedUpdate(int expectedCalls) {
        ArgumentCaptor<EntityStateUpdate> captor = ArgumentCaptor.forClass(EntityStateUpdate.class);
        verify(entityStateService, times(expectedCalls)).reportState(captor.capture());
        return captor.getValue();
    }

    @Test
    void presenceOnIsMirroredAsBinarySensorOn() {
        service.reportPresence("wandtablet", true);

        EntityStateUpdate update = lastReportedUpdate(1);
        assertEquals("binary_sensor.tablet_wandtablet_presence", update.entityId());
        assertEquals("on", update.state());
        assertEquals("wandtablet", update.sourceRef());
    }

    @Test
    void presenceOffIsMirroredAsBinarySensorOff() {
        service.reportPresence("wandtablet", false);

        assertEquals("off", lastReportedUpdate(1).state());
    }

    @Test
    void staleTabletIsMarkedUnavailable() {
        service.reportPresence("wandtablet", true);
        clock.advanceSeconds(181);

        service.markStaleTabletsUnavailable();

        assertEquals("unavailable", lastReportedUpdate(2).state());
    }

    @Test
    void freshTabletStaysAvailable() {
        service.reportPresence("wandtablet", true);
        clock.advanceSeconds(60);

        service.markStaleTabletsUnavailable();

        verify(entityStateService, times(1)).reportState(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void unavailableIsOnlyReportedOnce() {
        service.reportPresence("wandtablet", true);
        clock.advanceSeconds(181);

        service.markStaleTabletsUnavailable();
        service.markStaleTabletsUnavailable();

        verify(entityStateService, times(2)).reportState(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void invalidTabletIdDoesNotPoisonTheSweep() {
        assertThrows(IllegalArgumentException.class, () -> service.reportPresence("!!!", true));

        service.reportPresence("wandtablet", true);
        clock.advanceSeconds(181);

        service.markStaleTabletsUnavailable();

        assertEquals("unavailable", lastReportedUpdate(2).state());
    }

    @Test
    void newReportRevivesUnavailableTablet() {
        service.reportPresence("wandtablet", true);
        clock.advanceSeconds(181);
        service.markStaleTabletsUnavailable();

        service.reportPresence("wandtablet", true);

        assertEquals("on", lastReportedUpdate(3).state());
    }

    @Test
    void batteryIsMirroredAsPercentSensor() {
        service.reportBattery("wandtablet", 57, true);

        EntityStateUpdate update = lastReportedUpdate(1);
        assertEquals("sensor.tablet_wandtablet_battery", update.entityId());
        assertEquals("57", update.state());
        assertEquals(Map.of("unit", "%", "charging", true), update.attributes());
    }

    @Test
    void missingOrImplausibleBatteryReportsNothing() {
        service.reportBattery("wandtablet", null, null);
        service.reportBattery("wandtablet", -1, true);
        service.reportBattery("wandtablet", 101, true);

        verifyNoInteractions(entityStateService);
    }

    @Test
    void staleTabletMarksBatteryUnavailableAndKeepsAttributes() {
        service.reportPresence("wandtablet", true);
        service.reportBattery("wandtablet", 57, false);
        clock.advanceSeconds(181);

        service.markStaleTabletsUnavailable();

        EntityStateUpdate update = lastReportedUpdate(4);
        assertEquals("sensor.tablet_wandtablet_battery", update.entityId());
        assertEquals("unavailable", update.state());
        assertEquals(Map.of("unit", "%", "charging", false), update.attributes());
    }

    @Test
    void silentTabletFromBeforeARestartBecomesUnavailable() {
        storedBattery();

        service.markStaleTabletsUnavailable();
        clock.advanceSeconds(181);
        service.markStaleTabletsUnavailable();

        EntityStateUpdate update = lastReportedUpdate(2);
        assertEquals("sensor.tablet_wandtablet_battery", update.entityId());
        assertEquals("unavailable", update.state());
        assertEquals(Map.of("unit", "%", "charging", false), update.attributes());
    }

    @Test
    void storedTabletGetsAFullHeartbeatPeriodAfterARestart() {
        storedBattery();

        service.markStaleTabletsUnavailable();
        clock.advanceSeconds(120);
        service.markStaleTabletsUnavailable();

        verify(entityStateService, never()).reportState(any());
    }

    @Test
    void failedReadOfStoredTabletsIsRetried() {
        EntityState stored = storedBattery();
        when(entityStateService.find(null, EntitySource.TABLET))
                .thenThrow(new IllegalStateException("db"))
                .thenReturn(List.of(stored));

        service.markStaleTabletsUnavailable();
        service.markStaleTabletsUnavailable();
        clock.advanceSeconds(181);
        service.markStaleTabletsUnavailable();

        assertEquals("unavailable", lastReportedUpdate(2).state());
    }

    private EntityState storedBattery() {
        EntityState stored = EntityState.builder()
                .entityId("sensor.tablet_wandtablet_battery")
                .source(EntitySource.TABLET)
                .sourceRef("wandtablet")
                .state("50")
                .attributes("{}")
                .build();
        when(entityStateService.find(null, EntitySource.TABLET)).thenReturn(List.of(stored));
        when(responseMapper.parseAttributes("{}")).thenReturn(Map.of("unit", "%", "charging", false));
        return stored;
    }
}
