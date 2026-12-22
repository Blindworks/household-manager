package com.household.manager.blink;

import com.household.manager.blink.BlinkSidecarClient.SidecarCamera;
import com.household.manager.entitystate.EntityDomain;
import com.household.manager.entitystate.EntityIds;
import com.household.manager.entitystate.EntitySource;
import com.household.manager.entitystate.EntityStateService;
import com.household.manager.entitystate.EntityStateUpdate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * A press on the Blink doorbell: fires {@code event.blink_<cameraId>_ring} for flows and keeps
 * the latest ring for the dialog of the wall tablet, which polls {@link #currentRing()}.
 *
 * <p>The ring lives in memory only: after a restart nobody is waiting at the door any more.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DoorbellService {

    static final String DOORBELL_TYPE = "doorbell";

    private final EntityStateService entityStateService;
    private final DoorbellSettingsService settingsService;
    private final BlinkSidecarClient client;
    private final Clock clock;

    private volatile ActiveRing latest;

    /** A press as reported by the sidecar. */
    public record RingReport(String cameraId, String cameraName, String ringId, String rangAt) {}

    /**
     * What the tablet shows. {@code active} is false when nobody rang recently.
     *
     * @param remainingSeconds counted by the server, so the tablet's clock does not matter
     */
    public record RingResponse(boolean active, String ringId, String cameraId, String cameraName,
                               Long remainingSeconds) {
        static final RingResponse NONE = new RingResponse(false, null, null, null, null);
    }

    private record ActiveRing(String ringId, String cameraId, String cameraName, Instant receivedAt) {}

    public void processRing(RingReport ring) {
        if (ring == null || ring.cameraId() == null || ring.cameraName() == null
                || ring.ringId() == null || ring.rangAt() == null) {
            log.warn("Incomplete doorbell report dropped: {}", ring);
            return;
        }
        ActiveRing known = latest;
        if (known != null && known.ringId().equals(ring.ringId())) {
            // The sidecar repeats a report whose answer it did not get.
            return;
        }
        show(ring.ringId(), ring.cameraId(), ring.cameraName());
        fireEventSafely(ring);
    }

    /** Opens the dialog without a press; fires no event, so no flow reacts to a test. */
    public void testRing() {
        SidecarCamera doorbell = client.listCameras().stream()
                .filter(camera -> DOORBELL_TYPE.equals(camera.type()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Keine Blink-Türklingel gefunden."));
        show("test-" + UUID.randomUUID(), doorbell.cameraId(), doorbell.name().trim());
    }

    public RingResponse currentRing() {
        ActiveRing ring = latest;
        if (ring == null) {
            return RingResponse.NONE;
        }
        DoorbellSettings settings = settingsService.current();
        long age = Duration.between(ring.receivedAt(), clock.instant()).toSeconds();
        long remaining = settings.displaySeconds() - age;
        if (!settings.enabled() || remaining <= 0) {
            return RingResponse.NONE;
        }
        return new RingResponse(true, ring.ringId(), ring.cameraId(), ring.cameraName(), remaining);
    }

    private void show(String ringId, String cameraId, String cameraName) {
        latest = new ActiveRing(ringId, cameraId, cameraName, clock.instant());
    }

    /** A failing event must not keep the dialog from opening. */
    private void fireEventSafely(RingReport ring) {
        try {
            entityStateService.reportEvent(EntityStateUpdate.builder()
                    .entityId(EntityIds.build(EntityDomain.EVENT, EntitySource.BLINK, ring.cameraId(), "ring"))
                    .domain(EntityDomain.EVENT)
                    .source(EntitySource.BLINK)
                    .sourceRef(ring.cameraId())
                    .friendlyName(ring.cameraName() + " Klingel")
                    .state("ring")
                    .attributes(Map.of("cameraName", ring.cameraName(), "rangAt", ring.rangAt()))
                    .build());
        } catch (Exception ex) {
            log.warn("Doorbell event of camera {} not fired: {}", ring.cameraId(), ex.getMessage());
        }
    }
}
