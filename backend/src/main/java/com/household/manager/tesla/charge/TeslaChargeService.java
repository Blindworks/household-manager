package com.household.manager.tesla.charge;

import tools.jackson.databind.ObjectMapper;
import com.household.manager.model.entity.TeslaCharge;
import com.household.manager.model.entity.TeslaStatePoint;
import com.household.manager.repository.TeslaChargeRepository;
import com.household.manager.repository.TeslaStatePointRepository;
import com.household.manager.tesla.TeslaVehicleAsleepEvent;
import com.household.manager.tesla.TeslaVehicleRefreshedEvent;
import com.household.manager.tesla.dto.TeslaChargesResponse;
import com.household.manager.tesla.place.TeslaPlaceMatcher;
import com.household.manager.tesla.state.TeslaVehicleStateKind;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Charge tracking of the Tesla. Uses only the regular {@code vehicle_data} poll (no extra Tesla
 * request, never wakes the car): every read and every "asleep" answer goes through
 * {@link TeslaChargeDetector}, finished sessions are stored in {@code tesla_charge}. Recording
 * never throws (the poll must not fail on it).
 *
 * <p>The detector lives in memory. Before the first event after a restart it replays the last
 * {@link #REPLAY_WINDOW} of {@code tesla_state_point} (finished sessions from the replay are
 * discarded, they were stored before the restart), so a session that was running during a deploy
 * keeps its real start time and start battery instead of starting at the first poll afterwards.
 */
@Service
@Slf4j
public class TeslaChargeService {

    public static final int DEFAULT_DAYS = 30;
    public static final int MAX_DAYS = 365;
    /** Id of the running session in answers (never a stored row). */
    public static final long CURRENT_ID = 0;
    static final Duration RETENTION = Duration.ofDays(5 * 365);
    /** How far back the state history is replayed after a restart. */
    static final Duration REPLAY_WINDOW = Duration.ofHours(24);
    /** Rows this young belong to the poll being handled right now (written by another listener). */
    private static final Duration CURRENT_POLL_MARGIN = Duration.ofSeconds(10);

    private final TeslaChargeRepository repository;
    private final TeslaStatePointRepository statePoints;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final TeslaChargeDetector detector = new TeslaChargeDetector();
    private boolean replayed;

    public TeslaChargeService(TeslaChargeRepository repository, TeslaStatePointRepository statePoints,
                              ObjectMapper objectMapper, Clock clock) {
        this.repository = repository;
        this.statePoints = statePoints;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @EventListener
    public void onRefreshed(TeslaVehicleRefreshedEvent event) {
        try {
            Optional<TeslaDetectedCharge> finished;
            synchronized (detector) {
                replayHistoryOnce(event.vehicle() == null ? null : event.vehicle().vin());
                finished = detector.update(event.vehicle(), clock.instant(), event.atHome());
            }
            finished.ifPresent(this::store);
        } catch (Exception ex) {
            log.warn("Tesla charge not recorded: {}", ex.getMessage());
        }
    }

    @EventListener
    public void onAsleep(TeslaVehicleAsleepEvent event) {
        try {
            Optional<TeslaDetectedCharge> finished;
            synchronized (detector) {
                replayHistoryOnce(event.vin());
                finished = detector.asleep(event.vin(), event.at());
            }
            finished.ifPresent(this::store);
        } catch (Exception ex) {
            log.warn("Tesla charge not recorded: {}", ex.getMessage());
        }
    }

    /** Caller holds the detector lock. Never throws; a failed replay just starts empty. */
    private void replayHistoryOnce(String vin) {
        if (replayed || vin == null || !detector.isEmpty()) {
            return;
        }
        replayed = true;
        try {
            LocalDateTime to = local(clock.instant().minus(CURRENT_POLL_MARGIN));
            List<TeslaStatePoint> rows = statePoints
                    .findByVinAndRecordedAtGreaterThanEqualAndRecordedAtLessThanEqualOrderByRecordedAtAscIdAsc(
                            vin, to.minus(REPLAY_WINDOW), to);
            for (TeslaStatePoint row : rows) {
                if (row.getState() == TeslaVehicleStateKind.ASLEEP) {
                    detector.asleep(vin, instant(row.getRecordedAt()));
                } else {
                    detector.replay(vin, toPoint(row));
                }
            }
            log.debug("Tesla charge detector primed from {} stored states", rows.size());
        } catch (Exception ex) {
            log.warn("Tesla charge history not replayed: {}", ex.getMessage());
        }
    }

    /** A stored read as the detector needs it; the per-session counters come from the snapshot JSON. */
    TeslaChargePoint toPoint(TeslaStatePoint row) {
        JsonNode charge = chargeNode(row.getSnapshot());
        LocalDateTime time = row.getMeasuredAt() != null ? row.getMeasuredAt() : row.getRecordedAt();
        boolean charging = "Charging".equalsIgnoreCase(row.getChargingState())
                || "Starting".equalsIgnoreCase(row.getChargingState());
        return new TeslaChargePoint(time == null ? null : instant(time), charging, row.getPluggedIn(),
                row.getLatitude(), row.getLongitude(), row.getOdometerKm(), row.getBatteryLevel(), row.getRangeKm(),
                row.getChargeLimit(), row.getChargerPowerKw(), number(charge, "energyAddedKwh"),
                number(charge, "rangeAddedKm"), bool(charge, "fastChargerPresent"), row.getOutsideTemp(),
                row.getAtHome());
    }

    private JsonNode chargeNode(String snapshot) {
        if (snapshot == null || snapshot.isBlank()) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(snapshot).get("charge");
            return node != null && node.isObject() ? node : null;
        } catch (JacksonException ex) {
            return null;
        }
    }

    private static Double number(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value != null && value.isNumber() ? value.asDouble() : null;
    }

    private static Boolean bool(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value != null && value.isBoolean() ? value.asBoolean() : null;
    }

    private Instant instant(LocalDateTime time) {
        return time.atZone(clock.getZone()).toInstant();
    }

    private void store(TeslaDetectedCharge charge) {
        repository.save(toEntity(charge));
        log.info("Tesla charge recorded: {} kWh, {} → {}", charge.energyAddedKwh(), charge.startedAt(), charge.endedAt());
    }

    /**
     * The session running right now as an unsaved row with id {@link #CURRENT_ID} (memory only, empty when the
     * car is not charging). Replays the stored history first after a restart, so the real start is kept.
     */
    public Optional<TeslaCharge> running(String vin) {
        if (vin == null) {
            return Optional.empty();
        }
        Optional<TeslaDetectedCharge> running;
        synchronized (detector) {
            replayHistoryOnce(vin);
            running = detector.running(vin);
        }
        return running.map(this::toEntity).map(c -> {
            c.setId(CURRENT_ID);
            return c;
        });
    }

    /** The running session as list entry (id {@link #CURRENT_ID}), with the saved place. */
    Optional<TeslaChargesResponse.Charge> runningCharge(String vin, TeslaPlaceMatcher places) {
        return running(vin).map(c -> toDto(c,
                repository.findFirstByVinAndStartedAtBeforeOrderByStartedAtDesc(vin, c.getStartedAt()).orElse(null))
                .named(places));
    }

    private TeslaCharge toEntity(TeslaDetectedCharge charge) {
        TeslaChargePoint start = charge.start();
        TeslaChargePoint end = charge.end();
        return TeslaCharge.builder()
                .vin(charge.vin())
                .startedAt(local(charge.startedAt()))
                .endedAt(local(charge.endedAt()))
                .latitude(start.latitude() != null ? start.latitude() : end.latitude())
                .longitude(start.longitude() != null ? start.longitude() : end.longitude())
                .atHome(start.atHome() != null ? start.atHome() : end.atHome())
                .odometerKm(start.odometerKm() != null ? start.odometerKm() : end.odometerKm())
                .startBattery(start.batteryLevel())
                .endBattery(end.batteryLevel())
                .startRangeKm(start.rangeKm())
                .endRangeKm(end.rangeKm())
                .chargeLimit(end.chargeLimit() != null ? end.chargeLimit() : start.chargeLimit())
                .energyAddedKwh(round(charge.energyAddedKwh(), 100))
                .rangeAddedKm(round(charge.rangeAddedKm(), 10))
                .maxPowerKw(round(charge.maxPowerKw(), 10))
                .fastCharger(charge.fastCharger())
                .outsideTemp(start.outsideTemp() != null ? start.outsideTemp() : end.outsideTemp())
                .polls(charge.polls())
                .curve(curveJson(charge.curve()))
                .build();
    }

    /** Like {@link #charges(String, int)}, with the saved place of each session and the running session. */
    public TeslaChargesResponse charges(String vin, int days, TeslaPlaceMatcher places) {
        TeslaChargesResponse r = charges(vin, days);
        return new TeslaChargesResponse(r.days(), r.count(), r.totalEnergyKwh(),
                r.charges().stream().map(c -> c.named(places)).toList())
                .withCurrent(runningCharge(vin, places).orElse(null));
    }

    /** Sessions that started within the last {@code days} days, newest first. */
    public TeslaChargesResponse charges(String vin, int days) {
        if (days < 1 || days > MAX_DAYS) {
            throw new IllegalArgumentException("Der Zeitraum muss zwischen 1 und " + MAX_DAYS + " Tagen liegen.");
        }
        LocalDateTime from = local(clock.instant()).minusDays(days);
        List<TeslaCharge> rows = vin != null
                ? repository.findByVinAndStartedAtGreaterThanEqualOrderByStartedAtDesc(vin, from)
                : repository.findByStartedAtGreaterThanEqualOrderByStartedAtDesc(from);
        TeslaCharge previousOfOldest = vin != null && !rows.isEmpty()
                ? repository.findFirstByVinAndStartedAtBeforeOrderByStartedAtDesc(vin, rows.get(rows.size() - 1).getStartedAt())
                        .orElse(null)
                : null;
        List<TeslaChargesResponse.Charge> charges = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            TeslaCharge previous = i + 1 < rows.size() ? rows.get(i + 1) : previousOfOldest;
            charges.add(toDto(rows.get(i), previous));
        }
        double total = Math.round(charges.stream()
                .mapToDouble(c -> c.energyAddedKwh() == null ? 0 : c.energyAddedKwh()).sum() * 100) / 100.0;
        return new TeslaChargesResponse(days, charges.size(), total, charges);
    }

    /** Deletes sessions older than {@link #RETENTION}; returns the number of deleted rows. */
    public int purgeOld() {
        return repository.deleteByStartedAtBefore(local(clock.instant().minus(RETENTION)));
    }

    private TeslaChargesResponse.Charge toDto(TeslaCharge c, TeslaCharge previous) {
        Integer batteryAdded = c.getStartBattery() != null && c.getEndBattery() != null
                ? c.getEndBattery() - c.getStartBattery() : null;
        Double kmSince = previous != null && previous.getOdometerKm() != null && c.getOdometerKm() != null
                && c.getOdometerKm() >= previous.getOdometerKm()
                ? Math.round((c.getOdometerKm() - previous.getOdometerKm()) * 10) / 10.0 : null;
        long minutes = Duration.between(c.getStartedAt(), c.getEndedAt()).toMinutes();
        return new TeslaChargesResponse.Charge(c.getId(), c.getStartedAt(), c.getEndedAt(), Math.max(0, minutes),
                c.getLatitude(), c.getLongitude(), c.getAtHome(), c.getStartBattery(), c.getEndBattery(), batteryAdded,
                c.getStartRangeKm(), c.getEndRangeKm(), c.getChargeLimit(), c.getEnergyAddedKwh(), c.getRangeAddedKm(),
                c.getMaxPowerKw(), c.getFastCharger(), c.getOutsideTemp(), c.getOdometerKm(), kmSince, c.getPolls(), null,
                null, null, null, null, null, null, null, null);
    }

    private String curveJson(List<Number[]> curve) {
        try {
            return objectMapper.writeValueAsString(curve);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Charge curve not serializable", ex);
        }
    }

    private static Double round(Double value, int factor) {
        return value == null ? null : Math.round(value * factor) / (double) factor;
    }

    private LocalDateTime local(Instant instant) {
        return LocalDateTime.ofInstant(instant, clock.getZone()).withNano(0);
    }
}
