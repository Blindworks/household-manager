package com.household.manager.blink;

import com.household.manager.blink.BlinkSidecarClient.SidecarCamera;
import com.household.manager.blink.DoorbellService.RingReport;
import com.household.manager.entitystate.EntityStateService;
import com.household.manager.entitystate.EntityStateUpdate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DoorbellServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-22T09:00:00Z");
    private static final RingReport RING =
            new RingReport("393180", "Frontdoor", "r1", "2026-12-22T09:00:00+00:00");

    private final EntityStateService entityStateService = mock(EntityStateService.class);
    private final DoorbellSettingsService settingsService = mock(DoorbellSettingsService.class);
    private final BlinkSidecarClient client = mock(BlinkSidecarClient.class);
    private final Clock clock = mock(Clock.class);
    private final DoorbellService service =
            new DoorbellService(entityStateService, settingsService, client, clock);

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(NOW);
        when(settingsService.current()).thenReturn(new DoorbellSettings(true, 60));
    }

    @Test
    void ringFiresEventAndIsShownUntilTheTimeIsUp() {
        service.processRing(RING);

        ArgumentCaptor<EntityStateUpdate> event = ArgumentCaptor.forClass(EntityStateUpdate.class);
        verify(entityStateService).reportEvent(event.capture());
        assertThat(event.getValue().entityId()).isEqualTo("event.blink_393180_ring");

        when(clock.instant()).thenReturn(NOW.plusSeconds(20));
        assertThat(service.currentRing())
                .isEqualTo(new DoorbellService.RingResponse(true, "r1", "393180", "Frontdoor", 40L));

        when(clock.instant()).thenReturn(NOW.plusSeconds(60));
        assertThat(service.currentRing().active()).isFalse();
    }

    @Test
    void repeatedReportOfTheSamePressCountsOnce() {
        service.processRing(RING);
        when(clock.instant()).thenReturn(NOW.plusSeconds(30));
        service.processRing(RING);

        verify(entityStateService, times(1)).reportEvent(any());
        assertThat(service.currentRing().remainingSeconds()).isEqualTo(30);
    }

    @Test
    void switchedOffHidesTheDialogButStillFiresTheEvent() {
        when(settingsService.current()).thenReturn(new DoorbellSettings(false, 60));
        service.processRing(RING);

        verify(entityStateService).reportEvent(any());
        assertThat(service.currentRing().active()).isFalse();
    }

    @Test
    void failingEventDoesNotKeepTheDialogClosed() {
        doThrow(new IllegalStateException("db")).when(entityStateService).reportEvent(any());
        service.processRing(RING);
        assertThat(service.currentRing().active()).isTrue();
    }

    @Test
    void incompleteReportIsDropped() {
        service.processRing(new RingReport("1", "x", null, null));
        service.processRing(null);
        assertThat(service.currentRing().active()).isFalse();
        verifyNoInteractions(entityStateService);
    }

    @Test
    void testRingShowsTheDoorbellWithoutAnEvent() {
        when(client.listCameras()).thenReturn(List.of(
                new SidecarCamera("5", "Wohnzimmer ", "mini", true, null, "Zuhause", true),
                new SidecarCamera("393180", "Frontdoor", "doorbell", true, "ok", "Zuhause", true)));
        service.testRing();

        assertThat(service.currentRing().cameraId()).isEqualTo("393180");
        verifyNoInteractions(entityStateService);
    }

    @Test
    void testRingWithoutDoorbellIsRefused() {
        when(client.listCameras()).thenReturn(List.of());
        assertThatThrownBy(service::testRing).isInstanceOf(IllegalArgumentException.class);
    }
}
