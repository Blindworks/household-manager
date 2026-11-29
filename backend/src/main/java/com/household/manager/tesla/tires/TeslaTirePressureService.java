package com.household.manager.tesla.tires;

import com.household.manager.entitystate.EntityDomain;
import com.household.manager.entitystate.EntitySource;
import com.household.manager.entitystate.EntityStateUpdate;
import com.household.manager.model.entity.TeslaTirePressureReading;
import com.household.manager.repository.TeslaTirePressureReadingRepository;
import com.household.manager.tesla.TeslaEntityMapper;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.dto.TeslaTireHistoryResponse;
import com.household.manager.tesla.dto.TeslaTiresResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Tire pressures of the Tesla: the only definition of "low", the entities and the history.
 * Uses only what the regular {@code vehicle_data} poll already delivers, never an extra
 * Tesla request. Recording and entity building never throw (the poll must not fail on them).
 *
 * <p>Entities: {@code sensor.tesla_<vin>_tire_pressure_fl|fr|rl|rr} (bar) and
 * {@code binary_sensor.tesla_<vin>_tire_pressure_low} ({@code on} = at least one tire below the
 * threshold from Admin → Tesla or with Tesla's own TPMS warning). No {@code deviceClass}.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TeslaTirePressureService {

    /** A history point is written when the values changed or the last one is this old. */
    static final Duration RECORD_AT_LEAST_EVERY = Duration.ofHours(1);
    public static final int DEFAULT_HISTORY_DAYS = 30;
    public static final int MAX_HISTORY_DAYS = 90;
    static final Duration RETENTION = Duration.ofDays(365);

    private final TeslaTirePressureReadingRepository repository;
    private final TeslaTireSettingsService settings;
    private final Clock clock;

    /** Positions below {@code threshold} or with Tesla's own warning, in FL, FR, RL, RR order. */
    public static Set<TirePosition> lowTires(TeslaTirePressure tires, double threshold) {
        Set<TirePosition> low = EnumSet.noneOf(TirePosition.class);
        if (tires == null) {
            return low;
        }
        for (TirePosition position : TirePosition.values()) {
            Double value = tires.pressure(position);
            if ((value != null && value < threshold) || tires.teslaWarnings().contains(position)) {
                low.add(position);
            }
        }
        return low;
    }

    /** Entities for the snapshot; empty without pressures. Never throws. */
    public List<EntityStateUpdate> entities(TeslaVehicleSnapshot vehicle) {
        TeslaTirePressure tires = vehicle == null ? null : vehicle.tirePressure();
        if (tires == null || vehicle.vin() == null) {
            return List.of();
        }
        try {
            double threshold = settings.lowPressureBar();
            Set<TirePosition> low = lowTires(tires, threshold);
            String name = vehicle.displayName() != null ? vehicle.displayName() : "Tesla";
            Map<String, Object> attributes = attributes(tires, threshold, low);
            List<EntityStateUpdate> updates = new ArrayList<>();
            for (TirePosition position : TirePosition.values()) {
                Double value = tires.pressure(position);
                if (value == null) {
                    continue;
                }
                Map<String, Object> own = new HashMap<>(attributes);
                own.put("unit", "bar");
                updates.add(update(EntityDomain.SENSOR, vehicle.vin(), "tire_pressure_" + position.code(),
                        name + " Reifendruck " + position.label(), String.valueOf(value), own));
            }
            updates.add(update(EntityDomain.BINARY_SENSOR, vehicle.vin(), "tire_pressure_low",
                    name + " Reifendruck niedrig", low.isEmpty() ? "off" : "on", attributes));
            return updates;
        } catch (Exception ex) {
            log.warn("Tesla tire entities not built: {}", ex.getMessage());
            return List.of();
        }
    }

    /** Stores a history point when something changed. Never throws. */
    public void record(String vin, TeslaTirePressure tires) {
        if (vin == null || tires == null) {
            return;
        }
        try {
            Instant now = clock.instant();
            LocalDateTime at = local(tires.measuredAt() != null ? tires.measuredAt() : now)
                    .withNano(0);
            Optional<TeslaTirePressureReading> last = repository.findTopByVinOrderByRecordedAtDesc(vin);
            if (last.isPresent() && !shouldRecord(last.get(), tires, at)) {
                return;
            }
            repository.save(TeslaTirePressureReading.builder()
                    .vin(vin)
                    .recordedAt(at)
                    .frontLeft(tires.frontLeft())
                    .frontRight(tires.frontRight())
                    .rearLeft(tires.rearLeft())
                    .rearRight(tires.rearRight())
                    .build());
        } catch (Exception ex) {
            log.warn("Tesla tire pressure not recorded: {}", ex.getMessage());
        }
    }

    private boolean shouldRecord(TeslaTirePressureReading last, TeslaTirePressure tires, LocalDateTime at) {
        if (!at.isAfter(last.getRecordedAt())) {
            // same TPMS reading as before (car parked), or a clock step back
            return false;
        }
        boolean same = Objects.equals(last.getFrontLeft(), tires.frontLeft())
                && Objects.equals(last.getFrontRight(), tires.frontRight())
                && Objects.equals(last.getRearLeft(), tires.rearLeft())
                && Objects.equals(last.getRearRight(), tires.rearRight());
        return !same || !at.isBefore(last.getRecordedAt().plus(RECORD_AT_LEAST_EVERY));
    }

    /**
     * Current pressures. Without values in memory (restart, car asleep since) the last stored
     * point is shown, then without recommended pressures.
     */
    public TeslaTiresResponse view(TeslaVehicleSnapshot vehicle) {
        double threshold = settings.lowPressureBar();
        TeslaTirePressure tires = vehicle == null ? null : vehicle.tirePressure();
        if (tires == null) {
            tires = lastStored(vehicle == null ? null : vehicle.vin())
                    .map(r -> new TeslaTirePressure(r.getFrontLeft(), r.getFrontRight(), r.getRearLeft(),
                            r.getRearRight(), null, null, Set.of(), r.getRecordedAt().atZone(clock.getZone()).toInstant()))
                    .orElse(null);
        }
        if (tires == null) {
            return new TeslaTiresResponse(true, null, null, null, null, null, null, threshold, List.of(), null);
        }
        return new TeslaTiresResponse(true, tires.frontLeft(), tires.frontRight(), tires.rearLeft(),
                tires.rearRight(), tires.recommendedFront(), tires.recommendedRear(), threshold,
                codes(lowTires(tires, threshold)),
                tires.measuredAt() == null ? null : local(tires.measuredAt()));
    }

    public TeslaTireHistoryResponse history(String vin, int days, TeslaTirePressure current) {
        if (days < 1 || days > MAX_HISTORY_DAYS) {
            throw new IllegalArgumentException("Der Zeitraum muss zwischen 1 und " + MAX_HISTORY_DAYS + " Tagen liegen.");
        }
        double threshold = settings.lowPressureBar();
        String effectiveVin = vin != null ? vin
                : lastStored(null).map(TeslaTirePressureReading::getVin).orElse(null);
        List<TeslaTireHistoryResponse.Point> points = effectiveVin == null ? List.of()
                : repository.findByVinAndRecordedAtGreaterThanEqualOrderByRecordedAtAsc(
                                effectiveVin, local(clock.instant()).minusDays(days)).stream()
                        .map(r -> new TeslaTireHistoryResponse.Point(r.getRecordedAt(), r.getFrontLeft(),
                                r.getFrontRight(), r.getRearLeft(), r.getRearRight()))
                        .toList();
        return new TeslaTireHistoryResponse(days,
                current == null ? null : current.recommendedFront(),
                current == null ? null : current.recommendedRear(),
                threshold, points);
    }

    private Optional<TeslaTirePressureReading> lastStored(String vin) {
        try {
            return vin != null ? repository.findTopByVinOrderByRecordedAtDesc(vin)
                    : repository.findTopByOrderByRecordedAtDesc();
        } catch (Exception ex) {
            log.warn("Last Tesla tire pressure not readable: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    /** Deletes points older than {@link #RETENTION}; returns the number of deleted rows. */
    public int purgeOld() {
        return repository.deleteByRecordedAtBefore(local(clock.instant().minus(RETENTION)));
    }

    private static Map<String, Object> attributes(TeslaTirePressure tires, double threshold, Set<TirePosition> low) {
        Map<String, Object> attributes = new HashMap<>();
        for (TirePosition position : TirePosition.values()) {
            Double value = tires.pressure(position);
            if (value != null) {
                attributes.put("pressure" + position.name(), value);
            }
        }
        if (tires.recommendedFront() != null) {
            attributes.put("recommendedFront", tires.recommendedFront());
        }
        if (tires.recommendedRear() != null) {
            attributes.put("recommendedRear", tires.recommendedRear());
        }
        attributes.put("lowPressureBar", threshold);
        attributes.put("lowTires", codes(low));
        if (tires.measuredAt() != null) {
            attributes.put("measuredAt", tires.measuredAt().toString());
        }
        return attributes;
    }

    private static List<String> codes(Set<TirePosition> positions) {
        return positions.stream().map(Enum::name).toList();
    }

    private static EntityStateUpdate update(EntityDomain domain, String vin, String suffix, String name,
                                            String state, Map<String, Object> attributes) {
        return EntityStateUpdate.builder()
                .entityId(TeslaEntityMapper.entityId(domain, vin, suffix))
                .domain(domain)
                .source(EntitySource.TESLA)
                .sourceRef(vin)
                .friendlyName(name)
                .state(state)
                .attributes(attributes)
                .build();
    }

    private LocalDateTime local(Instant instant) {
        return LocalDateTime.ofInstant(instant, clock.getZone());
    }
}
