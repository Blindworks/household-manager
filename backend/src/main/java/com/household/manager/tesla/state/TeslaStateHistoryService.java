package com.household.manager.tesla.state;

import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.databind.ObjectMapper;
import com.household.manager.model.entity.TeslaStatePoint;
import com.household.manager.repository.TeslaStatePointRepository;
import com.household.manager.tesla.TeslaVehicleAsleepEvent;
import com.household.manager.tesla.TeslaVehicleRefreshedEvent;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.dto.TeslaStatesResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * State history of the Tesla (Tessie "historical states"): every regular read and every "asleep"
 * answer is stored as one row in {@code tesla_state_point} with the state, the key values as columns
 * (for analyses in SQL) and the complete parsed read as JSON in {@code snapshot}. Uses only the
 * existing poll (no extra Tesla request, never wakes the car). Recording never throws.
 */
@Service
@Slf4j
public class TeslaStateHistoryService {

    public static final int DEFAULT_HOURS = 24;
    public static final int MAX_HOURS = 90 * 24;
    static final Duration RETENTION = Duration.ofDays(365);
    static final Duration MIN_MAX_GAP = Duration.ofMinutes(20);
    static final int MAX_POINTS = 500;

    private final TeslaStatePointRepository repository;
    private final Clock clock;
    private final ObjectMapper snapshotMapper;

    public TeslaStateHistoryService(TeslaStatePointRepository repository, Clock clock, ObjectMapper objectMapper) {
        this.repository = repository;
        this.clock = clock;
        this.snapshotMapper = objectMapper.rebuild()
                .changeDefaultPropertyInclusion(inclusion -> inclusion.withValueInclusion(JsonInclude.Include.NON_NULL))
                .build();
    }

    @EventListener
    public void onRefreshed(TeslaVehicleRefreshedEvent event) {
        try {
            TeslaVehicleSnapshot vehicle = event.vehicle();
            if (vehicle == null || vehicle.vin() == null) {
                return;
            }
            repository.save(TeslaStatePoint.builder()
                    .vin(vehicle.vin())
                    .recordedAt(local(clock.instant()))
                    .state(TeslaVehicleStateKind.of(vehicle))
                    .batteryLevel(vehicle.batteryLevel())
                    .rangeKm(vehicle.rangeKm())
                    .insideTemp(vehicle.insideTemp())
                    .outsideTemp(vehicle.outsideTemp())
                    .odometerKm(vehicle.odometerKm())
                    .chargerPowerKw(vehicle.chargerPowerKw())
                    .speedKmh(vehicle.speedKmh())
                    .chargingState(vehicle.chargingState())
                    .chargeLimit(vehicle.chargeLimit())
                    .pluggedIn(vehicle.pluggedIn())
                    .locked(vehicle.locked())
                    .sentryMode(vehicle.sentryMode())
                    .climateOn(vehicle.climateOn())
                    .shiftState(vehicle.shiftState())
                    .latitude(vehicle.latitude())
                    .longitude(vehicle.longitude())
                    .heading(vehicle.heading())
                    .atHome(event.atHome())
                    .softwareVersion(vehicle.softwareVersion())
                    .measuredAt(vehicle.measuredAt() == null ? null : local(vehicle.measuredAt()))
                    .snapshot(snapshotJson(vehicle))
                    .build());
        } catch (Exception ex) {
            log.warn("Tesla state point not recorded: {}", ex.getMessage());
        }
    }

    @EventListener
    public void onAsleep(TeslaVehicleAsleepEvent event) {
        try {
            if (event.vin() == null) {
                return;
            }
            repository.save(TeslaStatePoint.builder()
                    .vin(event.vin())
                    .recordedAt(local(event.at() != null ? event.at() : clock.instant()))
                    .state(TeslaVehicleStateKind.ASLEEP)
                    .build());
        } catch (Exception ex) {
            log.warn("Tesla state point not recorded: {}", ex.getMessage());
        }
    }

    /** The complete parsed read as compact JSON, {@code null} if it cannot be written. */
    private String snapshotJson(TeslaVehicleSnapshot vehicle) {
        try {
            return snapshotMapper.writeValueAsString(vehicle);
        } catch (Exception ex) {
            log.warn("Tesla state snapshot not serialized: {}", ex.getMessage());
            return null;
        }
    }

    /**
     * @param pollInterval current interval of the regular reads; a read counts for at most twice
     *                     this long plus five minutes (at least {@link #MIN_MAX_GAP})
     */
    public TeslaStatesResponse history(String vin, int hours, Duration pollInterval) {
        if (hours < 1 || hours > MAX_HOURS) {
            throw new IllegalArgumentException("Der Zeitraum muss zwischen 1 und " + MAX_HOURS + " Stunden liegen.");
        }
        LocalDateTime to = local(clock.instant());
        LocalDateTime from = to.minusHours(hours);
        Duration maxGap = maxGap(pollInterval);

        List<TeslaStatePoint> inWindow = vin != null
                ? repository.findByVinAndRecordedAtGreaterThanEqualAndRecordedAtLessThanEqualOrderByRecordedAtAscIdAsc(
                        vin, from, to)
                : repository.findByRecordedAtGreaterThanEqualAndRecordedAtLessThanEqualOrderByRecordedAtAscIdAsc(
                        from, to);
        List<TeslaStatePoint> withPrevious = new ArrayList<>();
        (vin != null
                ? repository.findTopByVinAndRecordedAtLessThanOrderByRecordedAtDescIdDesc(vin, from)
                : repository.findTopByRecordedAtLessThanOrderByRecordedAtDescIdDesc(from))
                .ifPresent(withPrevious::add);
        withPrevious.addAll(inWindow);

        List<TeslaStatesResponse.Segment> segments = TeslaStateTimeline.build(withPrevious, from, to, maxGap);
        return new TeslaStatesResponse(hours, from, to, maxGap.toMinutes(), totals(segments, from, to), segments,
                points(inWindow));
    }

    /** Deletes reads older than {@link #RETENTION}; returns the number of deleted rows. */
    public int purgeOld() {
        return repository.deleteByRecordedAtBefore(local(clock.instant().minus(RETENTION)));
    }

    static Duration maxGap(Duration pollInterval) {
        Duration gap = (pollInterval == null ? Duration.ZERO : pollInterval.multipliedBy(2)).plusMinutes(5);
        return gap.compareTo(MIN_MAX_GAP) < 0 ? MIN_MAX_GAP : gap;
    }

    private static List<TeslaStatesResponse.Total> totals(List<TeslaStatesResponse.Segment> segments,
                                                          LocalDateTime from, LocalDateTime to) {
        Map<TeslaVehicleStateKind, Long> seconds = new EnumMap<>(TeslaVehicleStateKind.class);
        segments.forEach(s -> seconds.merge(s.kind(), Duration.between(s.startedAt(), s.endedAt()).toSeconds(),
                Long::sum));
        long window = Math.max(1, Duration.between(from, to).toSeconds());
        return Arrays.stream(TeslaVehicleStateKind.values())
                .filter(seconds::containsKey)
                .map(kind -> {
                    long s = seconds.get(kind);
                    return new TeslaStatesResponse.Total(kind, Math.round(s / 60.0),
                            (int) Math.round(s * 100.0 / window));
                })
                .toList();
    }

    /** All reads, or for long windows averages of consecutive reads so the chart stays light. */
    static List<TeslaStatesResponse.Point> points(List<TeslaStatePoint> reads) {
        int size = (int) Math.ceil(reads.size() / (double) MAX_POINTS);
        List<TeslaStatesResponse.Point> points = new ArrayList<>();
        for (int i = 0; i < reads.size(); i += Math.max(1, size)) {
            points.add(point(reads.subList(i, Math.min(reads.size(), i + Math.max(1, size)))));
        }
        return points;
    }

    private static TeslaStatesResponse.Point point(List<TeslaStatePoint> bucket) {
        TeslaStatePoint middle = bucket.get(bucket.size() / 2);
        Double battery = average(bucket, p -> p.getBatteryLevel() == null ? null : p.getBatteryLevel().doubleValue());
        return new TeslaStatesResponse.Point(middle.getRecordedAt(), middle.getState(),
                battery == null ? null : (int) Math.round(battery),
                round(average(bucket, TeslaStatePoint::getRangeKm)),
                round(average(bucket, TeslaStatePoint::getInsideTemp)),
                round(average(bucket, TeslaStatePoint::getOutsideTemp)),
                round(average(bucket, TeslaStatePoint::getOdometerKm)),
                round(average(bucket, TeslaStatePoint::getChargerPowerKw)),
                round(average(bucket, TeslaStatePoint::getSpeedKmh)));
    }

    private static Double average(List<TeslaStatePoint> bucket, Function<TeslaStatePoint, Double> value) {
        return bucket.stream().map(value).filter(Objects::nonNull).mapToDouble(Double::doubleValue).average()
                .stream().boxed().findFirst().orElse(null);
    }

    private static Double round(Double value) {
        return value == null ? null : Math.round(value * 10) / 10.0;
    }

    private LocalDateTime local(Instant instant) {
        return LocalDateTime.ofInstant(instant, clock.getZone()).withNano(0);
    }
}
