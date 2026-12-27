package com.household.manager.washerdryer;

import com.household.manager.entitystate.EntityStateService;
import com.household.manager.entitystate.PowerSensorReachability;
import com.household.manager.entitystate.mapper.EntityStateResponseMapper;
import com.household.manager.model.entity.EntityState;
import com.household.manager.systemlog.SystemJobMonitor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Objects;

/**
 * Feeds the power reading of the shared plug into {@link WasherDryerClassifier} every 30 s
 * and reports the result. The state lives in memory; after a restart it is restored once from
 * {@code sensor.washer_dryer}. Never throws.
 */
@Component
@Slf4j
public class WasherDryerDetector {

    /** A power reading older than this is not trusted (Meross reports every minute). */
    static final Duration MAX_READING_AGE = Duration.ofMinutes(5);

    private final WasherDryerSettingsService settingsService;
    private final EntityStateService entityStateService;
    private final EntityStateResponseMapper responseMapper;
    private final WasherDryerEntityReporter reporter;
    private final WashCounterService washCounter;
    private final SystemJobMonitor jobMonitor;
    private final Clock clock;

    private WasherDryerState state;
    private boolean reported;

    public WasherDryerDetector(WasherDryerSettingsService settingsService, EntityStateService entityStateService,
                               EntityStateResponseMapper responseMapper, WasherDryerEntityReporter reporter,
                               WashCounterService washCounter, SystemJobMonitor jobMonitor, Clock clock) {
        this.settingsService = settingsService;
        this.entityStateService = entityStateService;
        this.responseMapper = responseMapper;
        this.reporter = reporter;
        this.washCounter = washCounter;
        this.jobMonitor = jobMonitor;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 30_000, initialDelay = 60_000)
    public void tick() {
        try {
            WasherDryerSettings settings = settingsService.current();
            if (!settings.enabled()) {
                jobMonitor.reportInactive("Erkennung Waschmaschine/Trockner ist ausgeschaltet");
                return;
            }
            evaluate(settings);
        } catch (Exception ex) {
            log.warn("Washer/dryer detection failed", ex);
            jobMonitor.reportFailure("Waschmaschine/Trockner: " + ex.getMessage());
        }
    }

    synchronized void evaluate(WasherDryerSettings settings) {
        if (state == null) {
            state = restore();
        }
        LocalDateTime now = LocalDateTime.now(clock);
        WasherDryerState next = WasherDryerClassifier.step(state, readWatts(settings.powerEntityId(), now), now, settings);
        boolean changed = next.mode() != state.mode() || !Objects.equals(next.lastFinished(), state.lastFinished())
                || !Objects.equals(next.lastFinishedAt(), state.lastFinishedAt());
        WasherDryerState previous = state;
        state = next;
        washCounter.onDetectionStep(previous, next);
        if (changed || !reported) {
            reporter.report(next, settings.powerEntityId());
            if (!reported) {
                washCounter.reportCurrent();
            }
            reported = true;
        }
    }

    /** Current detection state ({@link WasherDryerState#off()} before the first tick). */
    public synchronized WasherDryerState current() {
        return state == null ? WasherDryerState.off() : state;
    }

    /**
     * True while the dryer runs, or when the last finished run was the dryer and nothing has
     * started since. Lets the laundry module ignore "machine finished" signals of the dryer.
     */
    public synchronized boolean isDryerRunOrJustFinished() {
        WasherDryerState current = current();
        return current.mode() == MachineMode.DRYER
                || (current.mode() == MachineMode.OFF && current.lastFinished() == MachineMode.DRYER);
    }

    private Double readWatts(String entityId, LocalDateTime now) {
        EntityState entity = entityStateService.getByEntityId(entityId).orElse(null);
        if (entity == null || entity.getLastUpdated() == null
                || Duration.between(entity.getLastUpdated(), now).compareTo(MAX_READING_AGE) > 0) {
            return null;
        }
        if (PowerSensorReachability.isUnreachable(responseMapper.parseAttributes(entity.getAttributes()))) {
            return null;
        }
        try {
            return entity.getState() == null ? null : Double.valueOf(entity.getState().trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /** Resumes a run that was in progress before a restart; anything unreadable starts as off. */
    private WasherDryerState restore() {
        try {
            EntityState own = entityStateService.getByEntityId(WasherDryerEntityReporter.SENSOR_ENTITY_ID).orElse(null);
            if (own == null) {
                return WasherDryerState.off();
            }
            Map<String, Object> attributes = responseMapper.parseAttributes(own.getAttributes());
            MachineMode mode = MachineMode.fromStateValue(own.getState());
            LocalDateTime runningSince = parseTime(attributes.get(WasherDryerEntityReporter.ATTR_RUNNING_SINCE));
            MachineMode lastFinished = MachineMode.fromStateValue(
                    asString(attributes.get(WasherDryerEntityReporter.ATTR_LAST_FINISHED)));
            LocalDateTime lastFinishedAt = parseTime(attributes.get(WasherDryerEntityReporter.ATTR_LAST_FINISHED_AT));
            if (mode == null || (mode.isRunning() && runningSince == null)) {
                mode = MachineMode.OFF;
                runningSince = null;
            }
            return new WasherDryerState(mode, mode.isRunning() ? runningSince : null, null, lastFinished, lastFinishedAt);
        } catch (Exception ex) {
            log.warn("Washer/dryer state could not be restored, starting as off", ex);
            return WasherDryerState.off();
        }
    }

    private static String asString(Object value) {
        return value == null ? null : value.toString();
    }

    private static LocalDateTime parseTime(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return LocalDateTime.parse(value.toString(), WasherDryerEntityReporter.TIME_FORMAT);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }
}
