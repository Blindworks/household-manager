package com.household.manager.vision;

import com.household.manager.entitystate.EntityDomain;
import com.household.manager.entitystate.EntityIds;
import com.household.manager.entitystate.EntitySource;
import com.household.manager.entitystate.EntityStateService;
import com.household.manager.entitystate.EntityStateUpdate;
import com.household.manager.model.entity.VisionRecognition;
import com.household.manager.model.entity.VisionRecognitionImage;
import com.household.manager.repository.VisionRecognitionImageRepository;
import com.household.manager.repository.VisionRecognitionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Verarbeitet Erkennungs-Webhooks des blink-vision-Sidecars: persistiert die Historie
 * und feuert pro Meldung ein Entity-Event (event.vision_blink_door_person).
 * Hook-Muster wie {@link com.household.manager.entitystate.EntityStateService}: Persistenz-
 * und Event-Fehler reissen einander nicht mit. Ausbleibender Heartbeat setzt die Entitaet
 * auf "unavailable" (Muster aus {@link com.household.manager.tablet.TabletPresenceService}).
 */
@Service
@Slf4j
public class VisionRecognitionService {

    static final String SOURCE_REF = "blink door";
    static final String STATE_UNKNOWN = "unknown";
    static final String STATE_UNAVAILABLE = "unavailable";

    /** A clip older than this only goes into the history: nobody is at the door any more. */
    static final Duration MAX_EVENT_AGE = Duration.ofMinutes(5);

    /** Recognition reported by the sidecar; recordedAt = recording time of the clip, null = now. */
    public record RecognitionReport(List<RecognizedPerson> persons, int unknownFaces, byte[] thumbnail,
                                    byte[] image, Instant recordedAt) {}

    /** Eine erkannte Person mit Konfidenz (0..1). */
    public record RecognizedPerson(Long personId, String name, BigDecimal confidence) {}

    private final VisionRecognitionRepository repository;
    private final VisionRecognitionImageRepository imageRepository;
    private final EntityStateService entityStateService;
    private final VisionProperties properties;
    private final Clock clock;
    private final AtomicReference<Instant> lastHeartbeat = new AtomicReference<>();
    private final AtomicReference<Boolean> reportedUnavailable = new AtomicReference<>(false);

    public VisionRecognitionService(VisionRecognitionRepository repository,
                                    VisionRecognitionImageRepository imageRepository,
                                    EntityStateService entityStateService,
                                    VisionProperties properties,
                                    Clock clock) {
        this.repository = repository;
        this.imageRepository = imageRepository;
        this.entityStateService = entityStateService;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Bewusst NICHT {@code @Transactional}: Persistenz ({@link #persistSafely}) und
     * Event ({@link #fireEventSafely}) sind unabhaengige Hooks, die einander nicht
     * mitreissen duerfen — wie bei {@code TabletPresenceService.reportPresence} und
     * {@code EntityStateService.reportState} selbst gibt es hier keine gemeinsame
     * Atomaritaet zu wahren. {@code repository.save(...)} traegt seine eigene
     * Transaktionsgrenze (Spring-Data-Default), {@code reportEvent} ebenso
     * (REQUIRES_NEW in {@code EntityStateWriter}).
     */
    public void processRecognition(RecognitionReport report) {
        heartbeat();
        RecognizedPerson best = bestPerson(report);
        Instant recordedAt = report.recordedAt() == null ? clock.instant() : report.recordedAt();
        boolean alreadyKnown = persistSafely(report, best, recordedAt);
        if (alreadyKnown) {
            // Same clip analysed once more: its event has already fired.
            return;
        }
        // An event can unlock the door (auto-unlock flow), so a clip fetched late must not fire one.
        if (recordedAt.isBefore(clock.instant().minus(MAX_EVENT_AGE))) {
            log.info("Recognition from {} is too old for an event, stored in the history only", recordedAt);
            return;
        }
        fireEventSafely(report, best);
    }

    public void heartbeat() {
        heartbeatAt(clock.instant());
    }

    void heartbeatAt(Instant instant) {
        lastHeartbeat.set(instant);
        reportedUnavailable.set(false);
    }

    @Scheduled(fixedDelayString = "${vision.heartbeat-check-ms:60000}")
    public void checkHeartbeat() {
        if (!properties.isEnabled()) {
            return;
        }
        Instant last = lastHeartbeat.get();
        if (last == null || reportedUnavailable.get()) {
            return;
        }
        Duration timeout = Duration.ofSeconds(properties.getHeartbeatTimeoutSeconds());
        if (last.isBefore(clock.instant().minus(timeout))) {
            log.warn("blink-vision-Sidecar sendet keinen Heartbeat mehr, Entitaet geht auf unavailable");
            reportedUnavailable.set(true);
            entityStateService.reportState(baseUpdate(STATE_UNAVAILABLE, Map.of()));
        }
    }

    @Transactional(readOnly = true)
    public List<VisionRecognition> getRecent(int limit) {
        return repository.findAllByOrderByRecognizedAtDesc(PageRequest.of(0, limit));
    }

    @Transactional(readOnly = true)
    public Optional<byte[]> getImage(Long recognitionId) {
        return imageRepository.findById(recognitionId).map(VisionRecognitionImage::getImage);
    }

    /** Stores the recognition, or refreshes the row of the same recording. Returns whether that row existed. */
    private boolean persistSafely(RecognitionReport report, RecognizedPerson best, Instant recordedAt) {
        boolean alreadyKnown = false;
        try {
            LocalDateTime recognizedAt = LocalDateTime.ofInstant(recordedAt, clock.getZone());
            Optional<VisionRecognition> existing = repository.findFirstByRecognizedAt(recognizedAt);
            alreadyKnown = existing.isPresent();
            VisionRecognition recognition = existing.orElseGet(VisionRecognition::new);
            recognition.setRecognizedAt(recognizedAt);
            recognition.setPersonId(best == null ? null : best.personId());
            recognition.setPersonName(best == null ? null : best.name());
            recognition.setConfidence(best == null ? null : best.confidence());
            recognition.setUnknownFaces(report.unknownFaces());
            recognition.setThumbnail(report.thumbnail());
            VisionRecognition saved = repository.save(recognition);
            if (report.image() != null) {
                imageRepository.save(new VisionRecognitionImage(saved.getId(), report.image()));
            }
        } catch (Exception ex) {
            log.warn("Erkennung konnte nicht persistiert werden: {}", ex.getMessage());
        }
        return alreadyKnown;
    }

    private void fireEventSafely(RecognitionReport report, RecognizedPerson best) {
        try {
            Map<String, Object> attributes = new HashMap<>();
            attributes.put("unknownFaces", report.unknownFaces());
            String state = STATE_UNKNOWN;
            if (best != null) {
                state = best.name();
                attributes.put("personId", best.personId());
                attributes.put("confidence", best.confidence());
            }
            entityStateService.reportEvent(baseUpdate(state, attributes));
        } catch (Exception ex) {
            log.warn("Erkennungs-Event konnte nicht gefeuert werden: {}", ex.getMessage());
        }
    }

    private RecognizedPerson bestPerson(RecognitionReport report) {
        return report.persons().stream()
                .max(Comparator.comparing(RecognizedPerson::confidence))
                .orElse(null);
    }

    private EntityStateUpdate baseUpdate(String state, Map<String, Object> attributes) {
        return EntityStateUpdate.builder()
                .entityId(EntityIds.build(EntityDomain.EVENT, EntitySource.VISION, SOURCE_REF, "person"))
                .domain(EntityDomain.EVENT)
                .source(EntitySource.VISION)
                .sourceRef(SOURCE_REF)
                .friendlyName("Haustuer Gesichtserkennung")
                .state(state)
                .attributes(attributes)
                .build();
    }
}
