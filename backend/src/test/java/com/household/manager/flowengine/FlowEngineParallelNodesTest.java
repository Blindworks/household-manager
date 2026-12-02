package com.household.manager.flowengine;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.household.manager.audit.AuditActor;
import com.household.manager.audit.AuditActorContext;
import com.household.manager.flowengine.model.FlowDefinitionParser;
import com.household.manager.flowengine.model.NodeConfig;
import com.household.manager.systemlog.FlowPendingRunTracker;
import com.household.manager.systemlog.SystemLogStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.scheduling.TaskScheduler;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class FlowEngineParallelNodesTest {

    /** Fan-out of three device nodes behind the trigger, then one ordinary node behind the first device. */
    private static final String FAN_OUT = """
            { "nodes": [
                { "id": "t", "type": "test-trigger", "config": {} },
                { "id": "d1", "type": "slow-device", "config": {} },
                { "id": "d2", "type": "slow-device", "config": { "fail": "yes" } },
                { "id": "d3", "type": "slow-device", "config": {} },
                { "id": "after", "type": "recorder", "config": {} } ],
              "wires": [
                { "from": { "node": "t", "port": 0 }, "to": { "node": "d1" } },
                { "from": { "node": "t", "port": 0 }, "to": { "node": "d2" } },
                { "from": { "node": "t", "port": 0 }, "to": { "node": "d3" } },
                { "from": { "node": "d1", "port": 0 }, "to": { "node": "after" } } ] }
            """;

    /** Waits until all three siblings have started: this only finishes when they really run in parallel. */
    private static class SlowDeviceHandler implements ConcurrentNodeHandler {
        final CountDownLatch allStarted = new CountDownLatch(3);
        final List<AuditActor> actors = new CopyOnWriteArrayList<>();
        final List<String> runIds = new CopyOnWriteArrayList<>();

        public String type() { return "slow-device"; }
        public int outputPorts() { return 1; }
        public List<String> validate(NodeConfig config) { return List.of(); }
        public NodeResult handle(FlowMessage m, NodeConfig c, NodeContext ctx) {
            actors.add(AuditActorContext.get());
            FlowRunTrace.currentRunId().ifPresent(runIds::add);
            allStarted.countDown();
            try {
                if (!allStarted.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("siblings did not run in parallel");
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            if (c.string("fail").isPresent()) {
                throw new IllegalStateException("device offline");
            }
            return NodeResult.single(m);
        }
    }

    private static class RecordingHandler implements NodeHandler {
        final List<String> received = new CopyOnWriteArrayList<>();
        public String type() { return "recorder"; }
        public int outputPorts() { return 1; }
        public List<String> validate(NodeConfig config) { return List.of(); }
        public NodeResult handle(FlowMessage m, NodeConfig c, NodeContext ctx) {
            received.add(ctx.nodeId());
            return NodeResult.single(m);
        }
    }

    private static class TestTriggerHandler implements TriggerNodeHandler {
        public String type() { return "test-trigger"; }
        public int outputPorts() { return 1; }
        public List<String> validate(NodeConfig config) { return List.of(); }
        public Optional<String> watchedEntityId(NodeConfig config) { return Optional.of("sensor.x"); }
    }

    private final SlowDeviceHandler devices = new SlowDeviceHandler();
    private final RecordingHandler recorder = new RecordingHandler();
    private final FlowRunRecorder runRecorder = mock(FlowRunRecorder.class);
    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private FlowEngine engine;

    @BeforeEach
    void setUp() {
        FlowPendingRunTracker pendingRuns = mock(FlowPendingRunTracker.class);
        FlowRegistry registry = new FlowRegistry(List.of(new TestTriggerHandler(), devices, recorder), pendingRuns);
        engine = new FlowEngine(registry, Runnable::run, pool, mock(TaskScheduler.class), new DebugBuffer(),
                mock(FlowTriggerRecorder.class), runRecorder, pendingRuns);
        registry.setEngine(engine);
        registry.deploy(14L, new FlowDefinitionParser(new ObjectMapper()).parse(FAN_OUT));
    }

    @AfterEach
    void tearDown() {
        pool.shutdownNow();
    }

    @Test
    @SuppressWarnings("unchecked")
    void siblingDeviceNodesRunInParallelAndOneFailureDoesNotStopTheOthers() {
        engine.runFrom(14L, "t", 0, FlowMessage.of(Map.of()));

        assertThat(devices.allStarted.getCount()).isZero();
        assertThat(recorder.received).containsExactly("after");

        ArgumentCaptor<List<FlowRunTrace.Step>> steps = ArgumentCaptor.forClass(List.class);
        verify(runRecorder).record(eq(14L), anyString(), eq(SystemLogStatus.ERROR), steps.capture(),
                anyBoolean(), anyBoolean());
        assertThat(steps.getValue()).extracting(FlowRunTrace.Step::nodeId, FlowRunTrace.Step::outcome)
                .containsExactly(
                        tuple("t", "port:0"),
                        tuple("d1", "port:0"),
                        tuple("d2", "failed"),
                        tuple("d3", "no-target"),
                        tuple("after", "no-target"));
    }

    @Test
    void parallelNodesRunUnderTheFlowActorAndTheRunTrace() {
        engine.runFrom(14L, "t", 0, FlowMessage.of(Map.of()));

        assertThat(devices.actors).hasSize(3).containsOnly(AuditActor.flow(14L));
        assertThat(devices.runIds).hasSize(3).doesNotContainNull();
        assertThat(devices.runIds.stream().distinct()).hasSize(1);
    }

    @Test
    void workerThreadsAreLeftWithoutActorAfterwards() throws Exception {
        engine.runFrom(14L, "t", 0, FlowMessage.of(Map.of()));

        List<AuditActor> leftOver = new CopyOnWriteArrayList<>();
        for (int i = 0; i < 4; i++) {
            pool.submit(() -> leftOver.add(Optional.ofNullable(AuditActorContext.get())
                    .orElse(AuditActor.flow(-1L)))).get();
        }
        assertThat(leftOver).containsOnly(AuditActor.flow(-1L));
        verify(runRecorder).record(anyLong(), anyString(), eq(SystemLogStatus.ERROR), anyList(),
                anyBoolean(), anyBoolean());
    }
}
