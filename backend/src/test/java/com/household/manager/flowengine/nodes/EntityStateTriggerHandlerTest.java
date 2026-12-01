package com.household.manager.flowengine.nodes;

import com.household.manager.entitystate.EntityStateChangedEvent;
import com.household.manager.entitystate.EntityStateService;
import com.household.manager.flowengine.FlowMessage;
import com.household.manager.flowengine.FlowRunTrace;
import com.household.manager.flowengine.NodeContext;
import com.household.manager.flowengine.model.NodeConfig;
import com.household.manager.model.entity.EntityState;
import com.household.manager.systemlog.FlowPendingRunTracker;
import com.household.manager.systemlog.SystemHeartbeat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.TaskScheduler;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ScheduledFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EntityStateTriggerHandlerTest {

    @Mock
    private EntityStateService entityStateService;
    @Mock
    private TaskScheduler taskScheduler;
    @Mock
    private FlowPendingRunTracker tracker;
    @Mock
    private SystemHeartbeat heartbeat;

    private static final Instant NOW = Instant.parse("2026-12-01T07:04:00Z");
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private EntityStateTriggerHandler handler;
    private final ConcurrentMap<String, Object> state = new ConcurrentHashMap<>();
    private final List<FlowMessage> emitted = new java.util.ArrayList<>();
    private NodeContext ctx;

    @BeforeEach
    void setUp() {
        handler = new EntityStateTriggerHandler(entityStateService, tracker, heartbeat, clock);
        ctx = new NodeContext() {
            public long flowId() { return 1L; }
            public String nodeId() { return "t"; }
            public ConcurrentMap<String, Object> state() { return state; }
            public void emit(int port, FlowMessage message) { emitted.add(message); }
            public TaskScheduler scheduler() { return taskScheduler; }
            public void debug(String label, FlowMessage message) { }
            public void reportFailure(String reason) { }
        };
    }

    private NodeConfig config(Map<String, Object> values) {
        return new NodeConfig(values);
    }

    private EntityStateChangedEvent event(String oldState, String newState) {
        return new EntityStateChangedEvent("sensor.x", oldState, newState, Map.of("unit", "W"), LocalDateTime.now());
    }

    @Test
    void firesOnTransitionIntoRange() {
        NodeConfig cfg = config(Map.of("entityId", "sensor.x", "operator", "<", "value", "5"));

        handler.onEntityEvent(event("10", "4"), cfg, ctx);

        assertEquals(1, emitted.size());
        assertEquals("sensor.x", emitted.get(0).get("entityId"));
        assertEquals("4", emitted.get(0).get("newState"));
    }

    @Test
    void doesNotRefireWhileStayingInRange() {
        NodeConfig cfg = config(Map.of("entityId", "sensor.x", "operator", "<", "value", "5"));

        handler.onEntityEvent(event("4", "3"), cfg, ctx);

        assertTrue(emitted.isEmpty());
    }

    @Test
    void changedOperatorFiresOnEveryChange() {
        NodeConfig cfg = config(Map.of("entityId", "sensor.x", "operator", "changed"));

        handler.onEntityEvent(event("on", "off"), cfg, ctx);
        handler.onEntityEvent(event("off", "on"), cfg, ctx);

        assertEquals(2, emitted.size());
    }

    @Test
    void forSecondsSchedulesTimerInsteadOfFiring() {
        NodeConfig cfg = config(Map.of("entityId", "sensor.x", "operator", "<", "value", "5", "forSeconds", 180));
        ScheduledFuture<?> future = mock(ScheduledFuture.class);
        doReturn(future).when(taskScheduler).schedule(any(Runnable.class), any(Instant.class));

        handler.onEntityEvent(event("10", "4"), cfg, ctx);

        assertTrue(emitted.isEmpty());
        verify(taskScheduler).schedule(any(Runnable.class), any(Instant.class));
    }

    @Test
    void timerFiresOnlyIfConditionStillHolds() {
        NodeConfig cfg = config(Map.of("entityId", "sensor.x", "operator", "<", "value", "5", "forSeconds", 180));
        ScheduledFuture<?> future = mock(ScheduledFuture.class);
        ArgumentCaptor<Runnable> timerTask = ArgumentCaptor.forClass(Runnable.class);
        doReturn(future).when(taskScheduler).schedule(timerTask.capture(), any(Instant.class));

        handler.onEntityEvent(event("10", "4"), cfg, ctx);

        // Bedingung gilt noch -> feuert
        EntityState current = EntityState.builder().entityId("sensor.x").state("3").build();
        when(entityStateService.getByEntityId("sensor.x")).thenReturn(Optional.of(current));
        timerTask.getValue().run();
        assertEquals(1, emitted.size());

        // Bedingung gilt nicht mehr -> feuert nicht
        emitted.clear();
        handler.onEntityEvent(event("10", "4"), cfg, ctx);
        when(entityStateService.getByEntityId("sensor.x"))
                .thenReturn(Optional.of(EntityState.builder().entityId("sensor.x").state("50").build()));
        timerTask.getValue().run();
        assertTrue(emitted.isEmpty());
    }

    @Test
    void leavingRangeCancelsPendingTimer() {
        NodeConfig cfg = config(Map.of("entityId", "sensor.x", "operator", "<", "value", "5", "forSeconds", 180));
        ScheduledFuture<?> future = mock(ScheduledFuture.class);
        doReturn(future).when(taskScheduler).schedule(any(Runnable.class), any(Instant.class));

        handler.onEntityEvent(event("10", "4"), cfg, ctx);   // Timer startet
        handler.onEntityEvent(event("4", "50"), cfg, ctx);   // verlässt Bereich

        verify(future).cancel(false);
        assertTrue(emitted.isEmpty());
    }

    @Test
    void validateRequiresEntityIdOperatorAndValueForNumericOps() {
        assertFalse(handler.validate(config(Map.of())).isEmpty());
        assertFalse(handler.validate(config(Map.of("entityId", "e", "operator", "<"))).isEmpty());
        assertTrue(handler.validate(config(Map.of("entityId", "e", "operator", "changed"))).isEmpty());
        assertTrue(handler.validate(config(Map.of("entityId", "e", "operator", "<", "value", "5"))).isEmpty());
    }

    @Test
    void feuertBeimWiederanlaufenAusUnavailable() {
        NodeConfig config = config(Map.of(
                "entityId", "binary_sensor.zigbee_eingangstuer_contact",
                "operator", "==",
                "value", "on"));

        handler.onEntityEvent(event("unavailable", "on"), config, ctx);

        assertEquals(1, emitted.size(),
                "Ein verschluckter Schwellenalarm beim Wiederanlaufen wiegt schwerer "
                        + "als eine doppelte Meldung, deshalb feuert dieser Uebergang normal");
    }

    @Test
    void feuertNichtBeimAusfallNachUnavailable() {
        NodeConfig config = config(Map.of(
                "entityId", "binary_sensor.zigbee_eingangstuer_contact",
                "operator", "changed"));

        handler.onEntityEvent(event("on", "unavailable"), config, ctx);

        assertTrue(emitted.isEmpty(),
                "Der Ausfall selbst darf kein Ereignis sein");
    }

    @Test
    void feuertBeiChangedAusUnavailable() {
        NodeConfig config = config(Map.of(
                "entityId", "binary_sensor.zigbee_eingangstuer_contact",
                "operator", "changed"));

        handler.onEntityEvent(event("unavailable", "off"), config, ctx);

        assertEquals(1, emitted.size(),
                "Auch 'changed' feuert beim Wiederanlaufen wieder normal");
    }

    @Test
    void feuertWeiterhinBeiEchtemZustandswechsel() {
        NodeConfig config = config(Map.of(
                "entityId", "binary_sensor.zigbee_eingangstuer_contact",
                "operator", "==",
                "value", "on"));

        handler.onEntityEvent(event("off", "on"), config, ctx);

        assertEquals(1, emitted.size(),
                "Ein echter Wechsel muss unveraendert feuern");
    }

    @Test
    void feuertBeiUebergangAusUnknown() {
        NodeConfig config = config(Map.of(
                "entityId", "binary_sensor.zigbee_eingangstuer_contact",
                "operator", "==",
                "value", "on"));

        handler.onEntityEvent(event("unknown", "on"), config, ctx);

        assertEquals(1, emitted.size(),
                "'unknown' ist nicht 'unavailable' und darf nicht mit unterdrueckt werden");
    }

    @Test
    void wechselNachUnavailableStorniertLaufendenTimer() {
        NodeConfig config = config(Map.of(
                "entityId", "sensor.x", "operator", "<", "value", "5", "forSeconds", 180));
        ScheduledFuture<?> future = mock(ScheduledFuture.class);
        doReturn(future).when(taskScheduler).schedule(any(Runnable.class), any(Instant.class));

        handler.onEntityEvent(event("10", "4"), config, ctx);           // Timer startet
        handler.onEntityEvent(event("4", "unavailable"), config, ctx);  // Ausfall

        verify(future).cancel(false);
        assertTrue(emitted.isEmpty());
    }

    @Test
    void timerFeuertNichtWennEntitaetBeimAblaufUnavailableIst() {
        // "!=" ist bewusst gewaehlt: nur dort ist matches("unavailable", "!=", value)
        // wahr (String-Vergleich in StateComparator) - mit "==" liefe dieser Test auch
        // ohne den Riegel im Ablauf-Lambda gruen und bewiese nichts.
        NodeConfig config = config(Map.of(
                "entityId", "lock.nuki_x", "operator", "!=", "value", "locked", "forSeconds", 180));
        ScheduledFuture<?> future = mock(ScheduledFuture.class);
        ArgumentCaptor<Runnable> timerTask = ArgumentCaptor.forClass(Runnable.class);
        doReturn(future).when(taskScheduler).schedule(timerTask.capture(), any(Instant.class));

        handler.onEntityEvent(event("locked", "unlocked"), config, ctx);   // Timer startet

        when(entityStateService.getByEntityId("lock.nuki_x")).thenReturn(
                Optional.of(EntityState.builder().entityId("lock.nuki_x").state("unavailable").build()));
        timerTask.getValue().run();

        assertTrue(emitted.isEmpty(),
                "Ein Ausfall waehrend der Wartezeit darf beim Ablauf nicht doch noch feuern");
    }

    @Test
    void forSeconds_registersPendingRun_andEmitsSameRunId() {
        NodeConfig cfg = config(Map.of("entityId", "sensor.x", "operator", "<", "value", "5", "forSeconds", 180));
        ScheduledFuture<?> future = mock(ScheduledFuture.class);
        ArgumentCaptor<Runnable> timerTask = ArgumentCaptor.forClass(Runnable.class);
        doReturn(future).when(taskScheduler).schedule(timerTask.capture(), any(Instant.class));

        handler.onEntityEvent(event("10", "4"), cfg, ctx);

        ArgumentCaptor<String> runId = ArgumentCaptor.forClass(String.class);
        verify(tracker).register(eq(1L), eq("t"), runId.capture());
        assertNotNull(runId.getValue());
        when(entityStateService.getByEntityId("sensor.x"))
                .thenReturn(Optional.of(EntityState.builder().entityId("sensor.x").state("3").build()));
        timerTask.getValue().run();
        assertEquals(1, emitted.size());
        assertEquals(runId.getValue(), emitted.get(0).get(FlowRunTrace.RUN_ID_KEY));
        // Abschluss uebernimmt die Engine beim Lauf der emittierten Message
        verify(tracker, never()).complete(any());
    }

    @Test
    void forSeconds_cancelledByStateChange_completesWithoutAbort() {
        NodeConfig cfg = config(Map.of("entityId", "sensor.x", "operator", "<", "value", "5", "forSeconds", 180));
        ScheduledFuture<?> future = mock(ScheduledFuture.class);
        doReturn(future).when(taskScheduler).schedule(any(Runnable.class), any(Instant.class));

        handler.onEntityEvent(event("10", "4"), cfg, ctx);   // Timer startet
        handler.onEntityEvent(event("4", "50"), cfg, ctx);   // verlässt Bereich

        ArgumentCaptor<String> runId = ArgumentCaptor.forClass(String.class);
        verify(tracker).register(eq(1L), eq("t"), runId.capture());
        verify(tracker).complete(runId.getValue());
        verify(tracker, never()).abortAll(anyLong(), any());
    }

    @Test
    void forSeconds_expiryWithoutMatch_completesRun() {
        NodeConfig cfg = config(Map.of("entityId", "sensor.x", "operator", "<", "value", "5", "forSeconds", 180));
        ScheduledFuture<?> future = mock(ScheduledFuture.class);
        ArgumentCaptor<Runnable> timerTask = ArgumentCaptor.forClass(Runnable.class);
        doReturn(future).when(taskScheduler).schedule(timerTask.capture(), any(Instant.class));

        handler.onEntityEvent(event("10", "4"), cfg, ctx);
        when(entityStateService.getByEntityId("sensor.x"))
                .thenReturn(Optional.of(EntityState.builder().entityId("sensor.x").state("50").build()));
        timerTask.getValue().run();

        ArgumentCaptor<String> runId = ArgumentCaptor.forClass(String.class);
        verify(tracker).register(eq(1L), eq("t"), runId.capture());
        verify(tracker).complete(runId.getValue());
        assertTrue(emitted.isEmpty());
    }

    @Test
    void forSeconds_restartedTimer_completesPreviousRunAndRegistersNewOne() {
        NodeConfig cfg = config(Map.of("entityId", "sensor.x", "operator", "<", "value", "5", "forSeconds", 180));
        ScheduledFuture<?> future = mock(ScheduledFuture.class);
        doReturn(future).when(taskScheduler).schedule(any(Runnable.class), any(Instant.class));

        handler.onEntityEvent(event("10", "4"), cfg, ctx);
        handler.onEntityEvent(event("10", "3"), cfg, ctx);

        ArgumentCaptor<String> runIds = ArgumentCaptor.forClass(String.class);
        verify(tracker, times(2)).register(eq(1L), eq("t"), runIds.capture());
        assertNotEquals(runIds.getAllValues().get(0), runIds.getAllValues().get(1));
        verify(tracker).complete(runIds.getAllValues().get(0));
    }

    // --- Re-arm after restart / re-deploy -------------------------------------------------

    private static final String CONTACT = "binary_sensor.window_contact";

    private NodeConfig windowOpenFor15Min() {
        return config(Map.of("entityId", CONTACT, "operator", "==", "value", "on", "forSeconds", 900));
    }

    private void entityIs(String entityState, Instant lastChanged) {
        EntityState entity = EntityState.builder().entityId(CONTACT).state(entityState)
                .lastChanged(LocalDateTime.ofInstant(lastChanged, ZoneId.systemDefault())).build();
        when(entityStateService.getByEntityId(CONTACT)).thenReturn(Optional.of(entity));
    }

    private Instant scheduledAt() {
        ArgumentCaptor<Instant> at = ArgumentCaptor.forClass(Instant.class);
        verify(taskScheduler).schedule(any(Runnable.class), at.capture());
        return at.getValue();
    }

    @Test
    void register_schedulesRearmCheckOnlyForEqualsWithDwellTime() {
        handler.register(windowOpenFor15Min(), ctx);
        handler.register(config(Map.of("entityId", "sensor.x", "operator", "<", "value", "5", "forSeconds", 600)), ctx);
        handler.register(config(Map.of("entityId", CONTACT, "operator", "==", "value", "on")), ctx);

        verify(taskScheduler).schedule(any(Runnable.class),
                eq(NOW.plus(EntityStateTriggerHandler.REARM_DELAY)));
    }

    @Test
    void rearm_windowOpenedBeforeRestart_schedulesRemainingDwellTime() {
        entityIs("on", NOW.minusSeconds(600));
        doReturn(mock(ScheduledFuture.class)).when(taskScheduler).schedule(any(Runnable.class), any(Instant.class));

        handler.rearmIfAlreadyMatching(windowOpenFor15Min(), ctx, true);

        assertEquals(NOW.plusSeconds(300), scheduledAt());
        verify(tracker).register(eq(1L), eq("t"), any());
    }

    @Test
    void rearm_deadlineFellIntoDowntime_firesRightAway() {
        // Toilet window on 2026-12-01: opened 14 min before the restart, back up 2 min later.
        entityIs("on", NOW.minusSeconds(960));
        when(heartbeat.lastAliveBeforeStart()).thenReturn(Optional.of(NOW.minusSeconds(120)));
        doReturn(mock(ScheduledFuture.class)).when(taskScheduler).schedule(any(Runnable.class), any(Instant.class));

        handler.rearmIfAlreadyMatching(windowOpenFor15Min(), ctx, true);

        assertEquals(NOW, scheduledAt());
    }

    @Test
    void rearm_deadlineBeforeLastHeartbeat_alreadyFiredAndStaysQuiet() {
        entityIs("on", NOW.minusSeconds(7200));
        when(heartbeat.lastAliveBeforeStart()).thenReturn(Optional.of(NOW.minusSeconds(120)));

        handler.rearmIfAlreadyMatching(windowOpenFor15Min(), ctx, true);

        verifyNoInteractions(taskScheduler);
    }

    @Test
    void rearm_withoutHeartbeat_doesNotGuessAMissedDeadline() {
        entityIs("on", NOW.minusSeconds(960));
        when(heartbeat.lastAliveBeforeStart()).thenReturn(Optional.empty());

        handler.rearmIfAlreadyMatching(windowOpenFor15Min(), ctx, true);

        verifyNoInteractions(taskScheduler);
    }

    @Test
    void rearm_onRedeployInSameProcess_passedDeadlineHasFiredAlready() {
        entityIs("on", NOW.minusSeconds(960));

        handler.rearmIfAlreadyMatching(windowOpenFor15Min(), ctx, false);

        verifyNoInteractions(taskScheduler);
        verifyNoInteractions(heartbeat);
    }

    @Test
    void rearm_onRedeployInSameProcess_restoresRunningDwellTime() {
        entityIs("on", NOW.minusSeconds(100));
        doReturn(mock(ScheduledFuture.class)).when(taskScheduler).schedule(any(Runnable.class), any(Instant.class));

        handler.rearmIfAlreadyMatching(windowOpenFor15Min(), ctx, false);

        assertEquals(NOW.plusSeconds(800), scheduledAt());
    }

    @Test
    void rearm_conditionNotHolding_doesNothing() {
        entityIs("off", NOW.minusSeconds(100));

        handler.rearmIfAlreadyMatching(windowOpenFor15Min(), ctx, true);

        verifyNoInteractions(taskScheduler);
    }

    @Test
    void rearm_unavailableEntity_doesNothing() {
        entityIs("unavailable", NOW.minusSeconds(100));

        handler.rearmIfAlreadyMatching(config(Map.of("entityId", CONTACT, "operator", "==",
                "value", "unavailable", "forSeconds", 900)), ctx, true);

        verifyNoInteractions(taskScheduler);
    }

    @Test
    void rearm_afterCleanup_doesNothing() {
        Runnable cleanup = handler.register(windowOpenFor15Min(), ctx);
        cleanup.run();
        clearInvocations(taskScheduler);

        handler.rearmIfAlreadyMatching(windowOpenFor15Min(), ctx, true);

        verifyNoInteractions(entityStateService);
        verifyNoInteractions(taskScheduler);
    }

    @Test
    void rearm_lookupFails_neverThrows() {
        when(entityStateService.getByEntityId(CONTACT)).thenThrow(new IllegalStateException("db down"));

        assertDoesNotThrow(() -> handler.rearmIfAlreadyMatching(windowOpenFor15Min(), ctx, true));
        verifyNoInteractions(taskScheduler);
    }

    @Test
    void rearm_timerExpiry_emitsWhenWindowStillOpen() {
        entityIs("on", NOW.minusSeconds(600));
        ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
        doReturn(mock(ScheduledFuture.class)).when(taskScheduler).schedule(task.capture(), any(Instant.class));

        handler.rearmIfAlreadyMatching(windowOpenFor15Min(), ctx, true);
        task.getValue().run();

        assertEquals(1, emitted.size());
        assertEquals(CONTACT, emitted.get(0).get("entityId"));
        assertEquals("on", emitted.get(0).get("newState"));
    }
}
