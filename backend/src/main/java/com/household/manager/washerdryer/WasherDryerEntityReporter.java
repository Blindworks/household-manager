package com.household.manager.washerdryer;

import com.household.manager.entitystate.EntityDomain;
import com.household.manager.entitystate.EntitySource;
import com.household.manager.entitystate.EntityStateService;
import com.household.manager.entitystate.EntityStateUpdate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Mirrors the detection as entities, deliberately without deviceClass:
 * {@code sensor.washer_dryer} (off/starting/washer/dryer) plus one binary sensor per machine
 * for simple flow triggers ("dryer running → off" = dryer finished). The wash counter adds
 * {@code sensor.washer_wash_count} and {@code binary_sensor.washer_drum_cleaning_due}.
 */
@Component
@RequiredArgsConstructor
public class WasherDryerEntityReporter {

    public static final String SENSOR_ENTITY_ID = "sensor.washer_dryer";
    public static final String WASHER_ENTITY_ID = "binary_sensor.washer_running";
    public static final String DRYER_ENTITY_ID = "binary_sensor.dryer_running";
    public static final String WASH_COUNT_ENTITY_ID = "sensor.washer_wash_count";
    public static final String CLEANING_DUE_ENTITY_ID = "binary_sensor.washer_drum_cleaning_due";
    static final String ATTR_RUNNING_SINCE = "runningSince";
    static final String ATTR_LAST_FINISHED = "lastFinished";
    static final String ATTR_LAST_FINISHED_AT = "lastFinishedAt";
    static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final String SOURCE_REF = "washer-dryer";

    private final EntityStateService entityStateService;

    public void report(WasherDryerState state, String powerEntityId) {
        Map<String, Object> attributes = new LinkedHashMap<>();
        putTime(attributes, ATTR_RUNNING_SINCE, state.runningSince());
        if (state.lastFinished() != null) {
            attributes.put(ATTR_LAST_FINISHED, state.lastFinished().stateValue());
        }
        putTime(attributes, ATTR_LAST_FINISHED_AT, state.lastFinishedAt());
        attributes.put("powerEntityId", powerEntityId);
        entityStateService.reportState(EntityStateUpdate.builder()
                .entityId(SENSOR_ENTITY_ID)
                .domain(EntityDomain.SENSOR)
                .source(EntitySource.WASHER_DRYER)
                .sourceRef(SOURCE_REF)
                .friendlyName("Waschmaschine/Trockner")
                .state(state.mode().stateValue())
                .attributes(attributes)
                .build());
        reportBinary(WASHER_ENTITY_ID, "Waschmaschine aktiv (Stromkurve)", state.mode() == MachineMode.WASHER, state);
        reportBinary(DRYER_ENTITY_ID, "Trockner aktiv (Stromkurve)", state.mode() == MachineMode.DRYER, state);
    }

    public void reportWashCount(WashCount count) {
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put("threshold", count.threshold());
        attributes.put("cleaningDue", count.isCleaningDue());
        attributes.put("totalWashes", count.totalWashes());
        putTime(attributes, "lastCleanedAt", count.lastCleanedAt());
        entityStateService.reportState(EntityStateUpdate.builder()
                .entityId(WASH_COUNT_ENTITY_ID)
                .domain(EntityDomain.SENSOR)
                .source(EntitySource.WASHER_DRYER)
                .sourceRef(SOURCE_REF)
                .friendlyName("Waschgänge seit Trommelreinigung")
                .state(Integer.toString(count.washesSinceCleaning()))
                .attributes(attributes)
                .build());
        reportBinary(CLEANING_DUE_ENTITY_ID, "Trommelreinigung fällig", count.isCleaningDue(), Map.of());
    }

    private void reportBinary(String entityId, String name, boolean on, WasherDryerState state) {
        Map<String, Object> attributes = new LinkedHashMap<>();
        if (on) {
            putTime(attributes, ATTR_RUNNING_SINCE, state.runningSince());
        }
        reportBinary(entityId, name, on, attributes);
    }

    private void reportBinary(String entityId, String name, boolean on, Map<String, Object> attributes) {
        entityStateService.reportState(EntityStateUpdate.builder()
                .entityId(entityId)
                .domain(EntityDomain.BINARY_SENSOR)
                .source(EntitySource.WASHER_DRYER)
                .sourceRef(SOURCE_REF)
                .friendlyName(name)
                .state(on ? "on" : "off")
                .attributes(attributes)
                .build());
    }

    private static void putTime(Map<String, Object> attributes, String key, LocalDateTime value) {
        if (value != null) {
            attributes.put(key, value.format(TIME_FORMAT));
        }
    }
}
