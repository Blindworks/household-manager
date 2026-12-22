package com.household.manager.tablet;

import com.household.manager.entitystate.EntityDomain;
import com.household.manager.entitystate.EntityIds;
import com.household.manager.entitystate.EntitySource;
import com.household.manager.entitystate.EntityStateService;
import com.household.manager.entitystate.mapper.EntityStateResponseMapper;
import com.household.manager.entitystate.EntityStateUpdate;
import com.household.manager.model.entity.EntityState;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Nimmt Präsenz-Meldungen der Wandtablet-App entgegen und spiegelt sie als
 * Binärsensor in den Entity-State-Layer. Tablets registrieren sich implizit
 * mit der ersten Meldung; bleibt der Heartbeat aus, geht die Entität auf
 * "unavailable".
 * <p>
 * Newer app versions also send the tablet's battery level, mirrored as
 * {@code sensor.tablet_<id>_battery} (percent). It follows the same heartbeat.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TabletPresenceService {

    static final String STATE_ON = "on";
    static final String STATE_OFF = "off";
    static final String STATE_UNAVAILABLE = "unavailable";
    static final Duration OFFLINE_THRESHOLD = Duration.ofSeconds(180);

    private record TabletPresence(boolean present, Instant lastSeen, boolean unavailable) {
    }

    private record TabletBattery(Boolean charging) {
    }

    private final EntityStateService entityStateService;
    private final EntityStateResponseMapper responseMapper;
    private final Clock clock;
    private final Map<String, TabletPresence> tablets = new ConcurrentHashMap<>();
    /** Last known battery per tablet, kept so that "unavailable" preserves the attributes. */
    private final Map<String, TabletBattery> batteries = new ConcurrentHashMap<>();
    private boolean storedTabletsRestored;

    public void reportPresence(String tabletId, boolean present) {
        String state = present ? STATE_ON : STATE_OFF;
        // schlägt bei ungültiger tabletId fehl, bevor die Map verändert wird
        String entityId = presenceEntityId(tabletId);
        tablets.put(tabletId, new TabletPresence(present, clock.instant(), false));
        reportEntityState(entityId, tabletId, state);
    }

    /** A missing or implausible level reports nothing: the value switches a charger, so it is never guessed. */
    public void reportBattery(String tabletId, Integer percent, Boolean charging) {
        if (percent == null) {
            return;
        }
        if (percent < 0 || percent > 100) {
            log.warn("Tablet '{}' reported an implausible battery level: {}", tabletId, percent);
            return;
        }
        TabletBattery battery = new TabletBattery(charging);
        batteries.put(tabletId, battery);
        reportBatteryState(tabletId, battery, String.valueOf(percent));
    }

    @Scheduled(fixedDelayString = "${tablet.presence.offline-check-ms:60000}")
    public void markStaleTabletsUnavailable() {
        restoreStoredTablets();
        Instant threshold = clock.instant().minus(OFFLINE_THRESHOLD);
        tablets.forEach((tabletId, presence) -> {
            if (!presence.unavailable() && presence.lastSeen().isBefore(threshold)) {
                tablets.put(tabletId, new TabletPresence(presence.present(), presence.lastSeen(), true));
                log.warn("Tablet '{}' sendet keinen Heartbeat mehr, Entität geht auf unavailable", tabletId);
                reportEntityState(presenceEntityId(tabletId), tabletId, STATE_UNAVAILABLE);
                TabletBattery battery = batteries.get(tabletId);
                if (battery != null) {
                    reportBatteryState(tabletId, battery, STATE_UNAVAILABLE);
                }
            }
        });
    }

    /**
     * Picks up the tablets known before a restart, with a fresh heartbeat period. Otherwise a tablet that
     * never reports again would keep its old battery level forever and a flow would leave its charger off.
     */
    private void restoreStoredTablets() {
        if (storedTabletsRestored) {
            return;
        }
        try {
            for (EntityState entity : entityStateService.find(null, EntitySource.TABLET)) {
                String tabletId = entity.getSourceRef();
                if (entity.getEntityId().equals(batteryEntityId(tabletId))) {
                    Object charging = responseMapper.parseAttributes(entity.getAttributes()).get("charging");
                    batteries.putIfAbsent(tabletId, new TabletBattery(charging instanceof Boolean b ? b : null));
                }
                tablets.putIfAbsent(tabletId, new TabletPresence(false, clock.instant(), false));
            }
            storedTabletsRestored = true;
        } catch (RuntimeException ex) {
            log.warn("Stored tablets could not be read, retrying with the next check: {}", ex.getMessage());
        }
    }

    private String batteryEntityId(String tabletId) {
        return EntityIds.build(EntityDomain.SENSOR, EntitySource.TABLET, tabletId, "battery");
    }

    private String presenceEntityId(String tabletId) {
        return EntityIds.build(EntityDomain.BINARY_SENSOR, EntitySource.TABLET, tabletId, "presence");
    }

    private void reportBatteryState(String tabletId, TabletBattery battery, String state) {
        Map<String, Object> attributes = new HashMap<>();
        attributes.put("unit", "%");
        if (battery.charging() != null) {
            attributes.put("charging", battery.charging());
        }
        entityStateService.reportState(EntityStateUpdate.builder()
                .entityId(batteryEntityId(tabletId))
                .domain(EntityDomain.SENSOR)
                .source(EntitySource.TABLET)
                .sourceRef(tabletId)
                .friendlyName(tabletId + " Akku")
                .state(state)
                .attributes(attributes)
                .build());
    }

    private void reportEntityState(String entityId, String tabletId, String state) {
        entityStateService.reportState(EntityStateUpdate.builder()
                .entityId(entityId)
                .domain(EntityDomain.BINARY_SENSOR)
                .source(EntitySource.TABLET)
                .sourceRef(tabletId)
                .friendlyName(tabletId + " Präsenz")
                .state(state)
                .attributes(Map.of("deviceClass", "presence"))
                .build());
    }
}
