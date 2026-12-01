package com.household.manager.flowengine.nodes;

import com.household.manager.entitystate.EntityStateChangedEvent;
import com.household.manager.entitystate.EntityStateService;
import com.household.manager.flowengine.FlowMessage;
import com.household.manager.flowengine.FlowRunTrace;
import com.household.manager.flowengine.NodeContext;
import com.household.manager.flowengine.NodeFieldDescriptor;
import com.household.manager.flowengine.NodeFieldType;
import com.household.manager.flowengine.StateComparator;
import com.household.manager.flowengine.TriggerNodeHandler;
import com.household.manager.flowengine.model.NodeConfig;
import com.household.manager.model.entity.EntityState;
import com.household.manager.systemlog.FlowPendingRunTracker;
import com.household.manager.systemlog.SystemHeartbeat;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;

/**
 * Trigger auf Entity-Zustandsänderungen. Edge-getriggert: feuert beim Übergang
 * IN den passenden Bereich (nicht bei jeder Änderung innerhalb). Mit forSeconds
 * startet stattdessen ein Timer; bei Ablauf wird der aktuelle Zustand erneut
 * geprüft; Verlassen des Bereichs storniert den Timer.
 * <p>
 * "unavailable" ist kein Ereignis der beobachteten Größe: der Übergang NACH
 * "unavailable" wird unterdrückt, der Übergang AUS "unavailable" heraus feuert
 * dagegen bewusst wieder normal (Details und die bekannte Ausnahme für
 * operator "!=" stehen im Kommentar in {@link #onEntityEvent}).
 * <p>
 * Ein laufender Verweildauer-Timer ist ein wartender Lauf mit eigener runId: er wird im
 * {@link FlowPendingRunTracker} vermerkt und beim Ablauf als {@code _runId} weitergereicht.
 * Verwirft der Timer regulär (Bereich verlassen, Bedingung beim Ablauf nicht mehr erfüllt),
 * wird der Vermerk still gelöscht.
 * <p>
 * A dwell timer lives only in memory, so a backend restart or a re-deploy used to drop it: a
 * window that was already open when the flow was registered never fired, because the trigger only
 * reacts to transitions. {@link #register} therefore re-arms the timer for {@code ==} conditions
 * that already hold, using the entity's {@code lastChanged} as the start of the dwell time (exact
 * only for {@code ==}: for range operators a value change inside the range moves lastChanged, so
 * a washing machine idling below 5 W would fire a false "finished" on every restart). A deadline
 * still ahead is scheduled as is. A deadline already passed fires right away only on the first
 * registration of the node in this process and only if it lies after the last heartbeat before
 * this start, i.e. it fell into the downtime; anything older already fired before the restart, and
 * on a re-deploy within the same process a passed deadline has fired already, too.
 * The check runs {@link #REARM_DELAY} after registration: the registry swaps the new graph in (and
 * aborts the old flow's pending runs) only after all triggers registered, so an immediate emit or
 * pending-run entry would hit the old graph.
 */
@Slf4j
@Component
public class EntityStateTriggerHandler implements TriggerNodeHandler {

    static final String STATE_KEY_TIMER = "pendingTimer";
    static final String STATE_KEY_TIMER_RUN_ID = "pendingTimerRunId";
    private static final String OP_CHANGED = "changed";
    private static final String STATE_UNAVAILABLE = "unavailable";

    private static final String OP_EQUALS = "==";
    static final String STATE_KEY_REGISTRATION_CANCELLED = "registrationCancelled";
    static final Duration REARM_DELAY = Duration.ofSeconds(2);

    private final EntityStateService entityStateService;
    private final FlowPendingRunTracker pendingRuns;
    private final SystemHeartbeat heartbeat;
    private final Clock clock;
    /** Nodes (flowId:nodeId) registered at least once in this process; see class comment. */
    private final Set<String> registeredNodes = ConcurrentHashMap.newKeySet();

    public EntityStateTriggerHandler(EntityStateService entityStateService, FlowPendingRunTracker pendingRuns,
                                     SystemHeartbeat heartbeat, Clock clock) {
        this.entityStateService = entityStateService;
        this.pendingRuns = pendingRuns;
        this.heartbeat = heartbeat;
        this.clock = clock;
    }

    @Override
    public String type() {
        return "entity-state-trigger";
    }

    @Override
    public int outputPorts() {
        return 1;
    }

    @Override
    public Optional<String> watchedEntityId(NodeConfig config) {
        return config.string("entityId");
    }

    @Override
    public List<NodeFieldDescriptor> fields() {
        return List.of(
                NodeFieldDescriptor.field("entityId", "Entity", NodeFieldType.ENTITY_REF, true),
                NodeFieldDescriptor.enumField("operator", "Operator", true,
                        List.of("<", "<=", ">", ">=", "==", "!=", "changed")),
                NodeFieldDescriptor.field("value", "Wert", NodeFieldType.STRING, false),
                NodeFieldDescriptor.field("forSeconds", "seit (Sek.)", NodeFieldType.NUMBER, false));
    }

    @Override
    public List<String> validate(NodeConfig config) {
        List<String> errors = new ArrayList<>();
        if (config.string("entityId").isEmpty()) {
            errors.add("entityId fehlt");
        }
        String operator = config.string("operator").orElse(null);
        if (operator == null) {
            errors.add("operator fehlt");
        } else if (!OP_CHANGED.equals(operator) && config.string("value").isEmpty()) {
            errors.add("value fehlt (nur bei operator 'changed' optional)");
        }
        return errors;
    }

    @Override
    public Runnable register(NodeConfig config, NodeContext ctx) {
        boolean firstInProcess = registeredNodes.add(ctx.flowId() + ":" + ctx.nodeId());
        scheduleRearmCheck(config, ctx, firstInProcess);
        // Cleanup beim Undeploy/Re-Deploy: laufenden Verweildauer-Timer stornieren,
        // damit er nicht verwaist in einen neuen Graphen feuert.
        return () -> {
            ctx.state().put(STATE_KEY_REGISTRATION_CANCELLED, Boolean.TRUE);
            cancelTimer(ctx);
        };
    }

    @Override
    public void onEntityEvent(EntityStateChangedEvent event, NodeConfig config, NodeContext ctx) {
        // Nur der Uebergang NACH "unavailable" wird unterdrueckt: der Ausfall selbst ist
        // kein Ereignis der beobachteten Groesse (sonst wuerde er bei operator "!=" oder
        // "changed" faelschlich feuern). Der Uebergang AUS "unavailable" heraus feuert
        // dagegen bewusst normal: ein verschluckter Schwellenalarm (z.B. Temperatur > 40
        // beim Wiederanlaufen mitten in einem Brand) wiegt schwerer als eine doppelte
        // Meldung (ein Tuerkontakt, der bei der Erholung auf "on" springt, war in diesem
        // Moment tatsaechlich offen — das ist eine Dopplung, keine Falschmeldung).
        //
        // Bekannte Ausnahme, NICHT Teil dieses Fixes: bei operator "!=" gilt schon
        // "unavailable" selbst als "!= <value>" (StateComparator vergleicht nicht-
        // numerische Werte als String), beforeMatched ist also bereits waehrend des
        // Ausfalls wahr. Die Erholung feuert dadurch NICHT — der Trigger bleibt bis zum
        // naechsten echten Verlassen-und-Wiederbetreten des Bereichs entwaffnet. Beispiel:
        // "Schloss nicht verriegelt" (lock.nuki_... != locked) meldet sich bei einem
        // Cloud-Ausfall waehrend "unlocked" beim Wiederanlaufen NICHT zurueck, obwohl das
        // Schloss offen ist. Bestehende StateComparator-Einschraenkung, hier bewusst nicht
        // behoben (vgl. denselben Befund bei EntityConditionHandler).
        if (STATE_UNAVAILABLE.equals(event.newState())) {
            cancelTimer(ctx);
            return;
        }

        String operator = config.string("operator").orElse(OP_CHANGED);

        if (OP_CHANGED.equals(operator)) {
            ctx.emit(0, toMessage(event, ctx));
            return;
        }

        String value = config.string("value").orElse(null);
        boolean nowMatches = StateComparator.matches(event.newState(), operator, value);
        boolean beforeMatched = StateComparator.matches(event.oldState(), operator, value);
        Integer forSeconds = config.integer("forSeconds").orElse(null);

        if (nowMatches && !beforeMatched) {
            if (forSeconds == null || forSeconds <= 0) {
                ctx.emit(0, toMessage(event, ctx));
            } else {
                startTimer(event, config, ctx, operator, value, Instant.now(clock).plusSeconds(forSeconds));
            }
        } else if (!nowMatches) {
            cancelTimer(ctx);
        }
    }

    private void startTimer(EntityStateChangedEvent event, NodeConfig config, NodeContext ctx,
                            String operator, String value, Instant fireAt) {
        synchronized (ctx.state()) {
            cancelTimerLocked(ctx);
            String entityId = config.string("entityId").orElseThrow();
            String runId = UUID.randomUUID().toString();
            pendingRuns.register(ctx.flowId(), ctx.nodeId(), runId);
            ScheduledFuture<?> future;
            try {
                future = ctx.scheduler().schedule(
                        () -> onTimerExpired(event, ctx, entityId, operator, value, runId),
                        fireAt);
            } catch (RuntimeException ex) {
                pendingRuns.complete(runId);
                throw ex;
            }
            ctx.state().put(STATE_KEY_TIMER, future);
            ctx.state().put(STATE_KEY_TIMER_RUN_ID, runId);
        }
    }

    /** Schedules {@link #rearmIfAlreadyMatching} for {@code ==} triggers with a dwell time. Never throws. */
    private void scheduleRearmCheck(NodeConfig config, NodeContext ctx, boolean firstInProcess) {
        if (config.integer("forSeconds").orElse(0) <= 0
                || !OP_EQUALS.equals(config.string("operator").orElse(null))) {
            return;
        }
        try {
            ctx.scheduler().schedule(() -> rearmIfAlreadyMatching(config, ctx, firstInProcess),
                    Instant.now(clock).plus(REARM_DELAY));
        } catch (RuntimeException ex) {
            log.warn("Flow {} node {}: dwell timer re-arm check could not be scheduled: {}",
                    ctx.flowId(), ctx.nodeId(), ex.getMessage());
        }
    }

    /**
     * Re-arms the dwell timer when the condition already holds at registration (see class comment).
     * Never throws: a failed lookup must not break the flow.
     */
    void rearmIfAlreadyMatching(NodeConfig config, NodeContext ctx, boolean firstInProcess) {
        try {
            if (ctx.state().containsKey(STATE_KEY_REGISTRATION_CANCELLED)
                    || ctx.state().containsKey(STATE_KEY_TIMER)) {
                return; // undeployed meanwhile, or a real transition already started a timer
            }
            Integer forSeconds = config.integer("forSeconds").orElse(null);
            String operator = config.string("operator").orElse(null);
            String value = config.string("value").orElse(null);
            String entityId = config.string("entityId").orElse(null);
            if (forSeconds == null || forSeconds <= 0 || !OP_EQUALS.equals(operator)
                    || value == null || entityId == null) {
                return;
            }
            EntityState entity = entityStateService.getByEntityId(entityId).orElse(null);
            if (entity == null || entity.getLastChanged() == null
                    || STATE_UNAVAILABLE.equals(entity.getState())
                    || !StateComparator.matches(entity.getState(), operator, value)) {
                return;
            }
            // lastChanged is written with LocalDateTime.now(), i.e. in the JVM default zone.
            Instant since = entity.getLastChanged().atZone(ZoneId.systemDefault()).toInstant();
            Instant deadline = since.plusSeconds(forSeconds);
            Instant now = Instant.now(clock);
            Instant fireAt;
            if (deadline.isAfter(now)) {
                fireAt = deadline;
            } else if (firstInProcess && missedDuringDowntime(deadline)) {
                fireAt = now;
            } else {
                return;
            }
            EntityStateChangedEvent event = new EntityStateChangedEvent(
                    entityId, null, entity.getState(), Map.of(), entity.getLastChanged());
            startTimer(event, config, ctx, operator, value, fireAt);
            log.info("Flow {} node {}: {} is already '{}' since {}, dwell timer re-armed for {}",
                    ctx.flowId(), ctx.nodeId(), entityId, entity.getState(), since, fireAt);
        } catch (RuntimeException ex) {
            log.warn("Flow {} node {}: dwell timer could not be re-armed: {}",
                    ctx.flowId(), ctx.nodeId(), ex.getMessage());
        }
    }

    /** The deadline lies after the last heartbeat before this start, so it could not fire back then. */
    private boolean missedDuringDowntime(Instant deadline) {
        return heartbeat.lastAliveBeforeStart()
                .map(lastAlive -> deadline.isAfter(lastAlive))
                .orElse(false);
    }

    /** Ohne Emit (Bedingung nicht mehr erfuellt, Fehler) wird der wartende Lauf still abgeschlossen. */
    private void onTimerExpired(EntityStateChangedEvent event, NodeContext ctx, String entityId,
                                String operator, String value, String runId) {
        ctx.state().remove(STATE_KEY_TIMER);
        // Bedingt entfernen: ein inzwischen neu gestarteter Timer behaelt seine eigene runId.
        ctx.state().remove(STATE_KEY_TIMER_RUN_ID, runId);
        boolean emitted = false;
        try {
            String currentState = entityStateService.getByEntityId(entityId)
                    .map(e -> e.getState()).orElse(null);
            // Ohne diese Sperre koennte "!=" bei unavailable (String-Vergleich, "wahr")
            // beim Ablauf ein Ereignis mit newState="unavailable" emittieren — genau
            // der Ausfall, den der Guard in onEntityEvent eigentlich verhindern soll.
            if (STATE_UNAVAILABLE.equals(currentState)) {
                return;
            }
            if (StateComparator.matches(currentState, operator, value)) {
                ctx.emit(0, toMessage(event, ctx).with("newState", currentState)
                        .with(FlowRunTrace.RUN_ID_KEY, runId));
                emitted = true;
            }
        } finally {
            if (!emitted) {
                pendingRuns.complete(runId);
            }
        }
    }

    private void cancelTimer(NodeContext ctx) {
        synchronized (ctx.state()) {
            cancelTimerLocked(ctx);
        }
    }

    private void cancelTimerLocked(NodeContext ctx) {
        Object pending = ctx.state().remove(STATE_KEY_TIMER);
        if (pending instanceof ScheduledFuture<?> future) {
            future.cancel(false);
        }
        Object runId = ctx.state().remove(STATE_KEY_TIMER_RUN_ID);
        if (runId != null) {
            pendingRuns.complete(runId.toString());
        }
    }

    private FlowMessage toMessage(EntityStateChangedEvent event, NodeContext ctx) {
        Map<String, Object> values = new HashMap<>();
        values.put("entityId", event.entityId());
        values.put("oldState", event.oldState());
        values.put("newState", event.newState());
        values.put("attributes", event.attributes());
        values.put("timestamp", event.timestamp());
        values.put("triggerNodeId", ctx.nodeId());
        return FlowMessage.of(values);
    }
}
