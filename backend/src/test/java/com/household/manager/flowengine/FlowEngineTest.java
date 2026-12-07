package com.household.manager.flowengine;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import com.household.manager.audit.AuditActor;
import com.household.manager.audit.AuditActorContext;
import com.household.manager.flowengine.model.FlowDefinitionParser;
import com.household.manager.flowengine.model.NodeConfig;
import com.household.manager.flowengine.nodes.DelayNodeHandler;
import com.household.manager.systemlog.FlowPendingRunTracker;
import org.mockito.InOrder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.inOrder;
import static org.mockito.ArgumentMatchers.anyString;

class FlowEngineTest {

    private final List<String> received = new CopyOnWriteArrayList<>();

    /** Sammelt empfangene Messages; 1 Ausgang, reicht weiter. */
    private class RecordingHandler implements NodeHandler {
        public String type() { return "recorder"; }
        public int outputPorts() { return 1; }
        public List<String> validate(NodeConfig config) { return List.of(); }
        public NodeResult handle(FlowMessage m, NodeConfig c, NodeContext ctx) {
            received.add(ctx.nodeId() + ":" + m.get("v"));
            return NodeResult.single(m);
        }
    }

    /** Router: schickt auf Port 0 oder 1 je nach config.port. */
    private static class RouterHandler implements NodeHandler {
        public String type() { return "router"; }
        public int outputPorts() { return 2; }
        public List<String> validate(NodeConfig config) { return List.of(); }
        public NodeResult handle(FlowMessage m, NodeConfig c, NodeContext ctx) {
            return NodeResult.port(c.integer("port").orElse(0), m);
        }
    }

    /** Wirft immer. */
    private static class FailingHandler implements NodeHandler {
        public String type() { return "failing"; }
        public int outputPorts() { return 1; }
        public List<String> validate(NodeConfig config) { return List.of(); }
        public NodeResult handle(FlowMessage m, NodeConfig c, NodeContext ctx) {
            throw new IllegalStateException("boom");
        }
    }

    /** Erfasst den waehrend handle() aktiven Audit-Aktor (Muster wie TelegramAgentServiceTest). */
    private static class ContextCapturingHandler implements NodeHandler {
        final AtomicReference<AuditActor> capturedActor = new AtomicReference<>();
        public String type() { return "context-capturing"; }
        public int outputPorts() { return 1; }
        public List<String> validate(NodeConfig config) { return List.of(); }
        public NodeResult handle(FlowMessage m, NodeConfig c, NodeContext ctx) {
            capturedActor.set(AuditActorContext.get());
            return NodeResult.single(m);
        }
    }

    private static class TestTriggerHandler implements TriggerNodeHandler {
        public String type() { return "test-trigger"; }
        public int outputPorts() { return 1; }
        public List<String> validate(NodeConfig config) { return List.of(); }
        public Optional<String> watchedEntityId(NodeConfig config) { return Optional.of("sensor.x"); }
    }

    private final FlowTriggerRecorder triggerRecorder = mock(FlowTriggerRecorder.class);
    private final FlowPendingRunTracker pendingRuns = mock(FlowPendingRunTracker.class);
    private FlowEngine engine;
    private FlowRegistry registry;
    private final FlowDefinitionParser parser = new FlowDefinitionParser(new JsonMapper());

    @BeforeEach
    void setUp() {
        List<NodeHandler> handlers = List.of(
                new RecordingHandler(), new RouterHandler(), new FailingHandler(), new TestTriggerHandler());
        registry = new FlowRegistry(handlers, pendingRuns);
        // Synchroner "Executor" (Runnable::run) macht die Tests deterministisch.
        engine = new FlowEngine(registry, Runnable::run,
                mock(org.springframework.scheduling.TaskScheduler.class), new DebugBuffer(), triggerRecorder,
                mock(FlowRunRecorder.class), pendingRuns);
        registry.setEngine(engine);
    }

    private void deploy(long flowId, String json) {
        registry.deploy(flowId, parser.parse(json));
    }

    @Test
    void traversesLinearChain() {
        deploy(1L, """
                { "nodes": [
                    { "id": "t", "type": "test-trigger", "config": {} },
                    { "id": "r1", "type": "recorder", "config": {} },
                    { "id": "r2", "type": "recorder", "config": {} } ],
                  "wires": [
                    { "from": { "node": "t", "port": 0 }, "to": { "node": "r1" } },
                    { "from": { "node": "r1", "port": 0 }, "to": { "node": "r2" } } ] }
                """);

        engine.runFrom(1L, "t", 0, FlowMessage.of(Map.of("v", "1")));

        assertEquals(List.of("r1:1", "r2:1"), received);
    }

    @Test
    void routerSendsOnlyToWiredPort() {
        deploy(1L, """
                { "nodes": [
                    { "id": "t", "type": "test-trigger", "config": {} },
                    { "id": "rt", "type": "router", "config": { "port": 1 } },
                    { "id": "yes", "type": "recorder", "config": {} },
                    { "id": "no", "type": "recorder", "config": {} } ],
                  "wires": [
                    { "from": { "node": "t", "port": 0 }, "to": { "node": "rt" } },
                    { "from": { "node": "rt", "port": 0 }, "to": { "node": "yes" } },
                    { "from": { "node": "rt", "port": 1 }, "to": { "node": "no" } } ] }
                """);

        engine.runFrom(1L, "t", 0, FlowMessage.of(Map.of("v", "1")));

        assertEquals(List.of("no:1"), received);
    }

    @Test
    void failingNodeAbortsOnlyItsBranch() {
        deploy(1L, """
                { "nodes": [
                    { "id": "t", "type": "test-trigger", "config": {} },
                    { "id": "bad", "type": "failing", "config": {} },
                    { "id": "afterBad", "type": "recorder", "config": {} },
                    { "id": "good", "type": "recorder", "config": {} } ],
                  "wires": [
                    { "from": { "node": "t", "port": 0 }, "to": { "node": "bad" } },
                    { "from": { "node": "t", "port": 0 }, "to": { "node": "good" } },
                    { "from": { "node": "bad", "port": 0 }, "to": { "node": "afterBad" } } ] }
                """);

        engine.runFrom(1L, "t", 0, FlowMessage.of(Map.of("v", "1")));

        assertEquals(List.of("good:1"), received);
    }

    @Test
    void hopLimitStopsCycles() {
        deploy(1L, """
                { "nodes": [
                    { "id": "t", "type": "test-trigger", "config": {} },
                    { "id": "a", "type": "recorder", "config": {} },
                    { "id": "b", "type": "recorder", "config": {} } ],
                  "wires": [
                    { "from": { "node": "t", "port": 0 }, "to": { "node": "a" } },
                    { "from": { "node": "a", "port": 0 }, "to": { "node": "b" } },
                    { "from": { "node": "b", "port": 0 }, "to": { "node": "a" } } ] }
                """);

        engine.runFrom(1L, "t", 0, FlowMessage.of(Map.of("v", "1")));

        assertEquals(100, received.size());
    }

    @Test
    void undeployedFlowIsIgnored() {
        deploy(1L, """
                { "nodes": [
                    { "id": "t", "type": "test-trigger", "config": {} },
                    { "id": "r1", "type": "recorder", "config": {} } ],
                  "wires": [ { "from": { "node": "t", "port": 0 }, "to": { "node": "r1" } } ] }
                """);
        registry.undeploy(1L);

        engine.runFrom(1L, "t", 0, FlowMessage.of(Map.of("v", "1")));

        assertTrue(received.isEmpty());
    }

    @Test
    void perNodeStateSurvivesAcrossExecutionsButNotRedeploy() {
        String def = """
                { "nodes": [
                    { "id": "t", "type": "test-trigger", "config": {} },
                    { "id": "r1", "type": "recorder", "config": {} } ],
                  "wires": [ { "from": { "node": "t", "port": 0 }, "to": { "node": "r1" } } ] }
                """;
        deploy(1L, def);
        registry.context(1L, "r1").state().put("k", "v");
        assertEquals("v", registry.context(1L, "r1").state().get("k"));

        deploy(1L, def); // Re-Deploy
        assertNull(registry.context(1L, "r1").state().get("k"));
    }

    @Test
    void undeployCancelsPendingDelayFutures() {
        List<NodeHandler> handlers = List.of(
                new RecordingHandler(), new RouterHandler(), new FailingHandler(),
                new TestTriggerHandler(), new DelayNodeHandler(pendingRuns));
        FlowRegistry reg = new FlowRegistry(handlers, pendingRuns);
        org.springframework.scheduling.TaskScheduler delayScheduler =
                mock(org.springframework.scheduling.TaskScheduler.class);
        ScheduledFuture<?> future = mock(ScheduledFuture.class);
        doReturn(future).when(delayScheduler).schedule(any(Runnable.class), any(Instant.class));
        FlowEngine delayEngine = new FlowEngine(reg, Runnable::run, delayScheduler, new DebugBuffer(), triggerRecorder,
                mock(FlowRunRecorder.class), pendingRuns);
        reg.setEngine(delayEngine);

        reg.deploy(2L, parser.parse("""
                { "nodes": [
                    { "id": "t", "type": "test-trigger", "config": {} },
                    { "id": "d", "type": "delay", "config": { "seconds": 300 } } ],
                  "wires": [ { "from": { "node": "t", "port": 0 }, "to": { "node": "d" } } ] }
                """));

        delayEngine.runFrom(2L, "t", 0, FlowMessage.of(Map.of("v", "1")));

        reg.undeploy(2L);

        verify(future).cancel(false);
    }

    @Test
    void nodeAusfuehrungLaeuftUnterFlowAktorUndWirdDanachGeleert() {
        ContextCapturingHandler capturing = new ContextCapturingHandler();
        FlowRegistry reg = new FlowRegistry(List.of(new TestTriggerHandler(), capturing), pendingRuns);
        FlowEngine capturingEngine = new FlowEngine(reg, Runnable::run,
                mock(org.springframework.scheduling.TaskScheduler.class), new DebugBuffer(), triggerRecorder,
                mock(FlowRunRecorder.class), pendingRuns);
        reg.setEngine(capturingEngine);
        reg.deploy(7L, parser.parse("""
                { "nodes": [
                    { "id": "t", "type": "test-trigger", "config": {} },
                    { "id": "c", "type": "context-capturing", "config": {} } ],
                  "wires": [ { "from": { "node": "t", "port": 0 }, "to": { "node": "c" } } ] }
                """));

        capturingEngine.runFrom(7L, "t", 0, FlowMessage.of(Map.of("v", "1")));

        assertEquals(AuditActor.flow(7L), capturing.capturedActor.get());
        assertNull(AuditActorContext.get());
    }

    @Test
    void startAnTriggerNodeWirdAlsAusloesungFestgehalten() {
        deploy(1L, """
                { "nodes": [
                    { "id": "t", "type": "test-trigger", "config": {} },
                    { "id": "r1", "type": "recorder", "config": {} } ],
                  "wires": [ { "from": { "node": "t", "port": 0 }, "to": { "node": "r1" } } ] }
                """);

        engine.runFrom(1L, "t", 0, FlowMessage.of(Map.of("v", "1")));

        verify(triggerRecorder).recordTriggered(1L);
    }

    @Test
    void fortsetzungAusNichtTriggerNodeVerschiebtDenAusloesezeitpunktNicht() {
        // Delay-/Timer-Nodes setzen den Lauf per emit an ihrer eigenen Node fort.
        deploy(1L, """
                { "nodes": [
                    { "id": "t", "type": "test-trigger", "config": {} },
                    { "id": "r1", "type": "recorder", "config": {} },
                    { "id": "r2", "type": "recorder", "config": {} } ],
                  "wires": [
                    { "from": { "node": "t", "port": 0 }, "to": { "node": "r1" } },
                    { "from": { "node": "r1", "port": 0 }, "to": { "node": "r2" } } ] }
                """);

        engine.runFrom(1L, "r1", 0, FlowMessage.of(Map.of("v", "1")));

        assertEquals(List.of("r2:1"), received);
        verify(triggerRecorder, never()).recordTriggered(anyLong());
    }

    private static final String TRIGGER_TO_RECORDER = """
            { "nodes": [
                { "id": "t", "type": "test-trigger", "config": {} },
                { "id": "r1", "type": "recorder", "config": {} },
                { "id": "r2", "type": "recorder", "config": {} } ],
              "wires": [
                { "from": { "node": "t", "port": 0 }, "to": { "node": "r1" } },
                { "from": { "node": "r1", "port": 0 }, "to": { "node": "r2" } } ] }
            """;

    @Test
    void fortsetzungSchliesstWartendenLaufAb() {
        deploy(1L, TRIGGER_TO_RECORDER);

        engine.runFrom(1L, "r1", 0, FlowMessage.of(Map.of("v", "1", FlowRunTrace.RUN_ID_KEY, "abc")));

        verify(pendingRuns).complete("abc");
    }

    @Test
    void triggerStartMitRunIdSchliesstForSecondsLaufAb() {
        deploy(1L, TRIGGER_TO_RECORDER);

        engine.runFrom(1L, "t", 0, FlowMessage.of(Map.of("v", "1", FlowRunTrace.RUN_ID_KEY, "xyz")));

        verify(pendingRuns).complete("xyz");
    }

    @Test
    void gewoehnlicherTriggerStartSchliesstNichtsAb() {
        deploy(1L, TRIGGER_TO_RECORDER);

        engine.runFrom(1L, "t", 0, FlowMessage.of(Map.of("v", "1")));

        verify(pendingRuns, never()).complete(anyString());
    }

    @Test
    void verketteteDelaysSchliessenAbBevorSieNeuRegistrieren() {
        List<NodeHandler> handlers = List.of(new TestTriggerHandler(), new DelayNodeHandler(pendingRuns));
        FlowRegistry reg = new FlowRegistry(handlers, pendingRuns);
        org.springframework.scheduling.TaskScheduler delayScheduler =
                mock(org.springframework.scheduling.TaskScheduler.class);
        doReturn(mock(ScheduledFuture.class)).when(delayScheduler).schedule(any(Runnable.class), any(Instant.class));
        FlowEngine delayEngine = new FlowEngine(reg, Runnable::run, delayScheduler, new DebugBuffer(), triggerRecorder,
                mock(FlowRunRecorder.class), pendingRuns);
        reg.setEngine(delayEngine);
        reg.deploy(2L, parser.parse("""
                { "nodes": [
                    { "id": "t", "type": "test-trigger", "config": {} },
                    { "id": "d1", "type": "delay", "config": { "seconds": 60 } },
                    { "id": "d2", "type": "delay", "config": { "seconds": 60 } } ],
                  "wires": [
                    { "from": { "node": "t", "port": 0 }, "to": { "node": "d1" } },
                    { "from": { "node": "d1", "port": 0 }, "to": { "node": "d2" } } ] }
                """));

        // Fortsetzung nach Ablauf von d1: derselbe Lauf wartet sofort wieder an d2
        delayEngine.runFrom(2L, "d1", 0, FlowMessage.of(Map.of(FlowRunTrace.RUN_ID_KEY, "abc")));

        InOrder order = inOrder(pendingRuns);
        order.verify(pendingRuns).complete("abc");
        order.verify(pendingRuns).register(2L, "d2", "abc");
    }
}
