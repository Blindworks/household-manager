package com.household.manager.tesla.activity;

import com.household.manager.model.entity.TeslaCharge;
import com.household.manager.model.entity.TeslaDrive;
import com.household.manager.model.entity.TeslaIdle;
import com.household.manager.repository.TeslaChargeRepository;
import com.household.manager.repository.TeslaDriveRepository;
import com.household.manager.repository.TeslaIdleRepository;
import com.household.manager.tesla.dto.TeslaActivityResponse;
import com.household.manager.tesla.dto.TeslaIdlesResponse;
import com.household.manager.tesla.idle.TeslaIdleService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Activity timeline of the Tesla (Tessie "Aktivität"): combines the recorded drives, charges and
 * parking periods of a window into one gap-free timeline with time per kind. Reads only the own
 * history (never a Tesla request). The running parking period comes from memory and is extended to
 * now, unless its last observation is older than {@link #MAX_RUNNING_EXTENSION} (polling stopped).
 */
@Service
@RequiredArgsConstructor
public class TeslaActivityService {

    public static final int DEFAULT_HOURS = 24;
    public static final int MAX_HOURS = 90 * 24;
    static final Duration MAX_RUNNING_EXTENSION = Duration.ofHours(12);

    private final TeslaDriveRepository driveRepository;
    private final TeslaChargeRepository chargeRepository;
    private final TeslaIdleRepository idleRepository;
    private final TeslaIdleService idleService;
    private final Clock clock;

    public TeslaActivityResponse activity(String vin, int hours) {
        if (hours < 1 || hours > MAX_HOURS) {
            throw new IllegalArgumentException("Der Zeitraum muss zwischen 1 und " + MAX_HOURS + " Stunden liegen.");
        }
        LocalDateTime to = LocalDateTime.now(clock).withNano(0);
        LocalDateTime from = to.minusHours(hours);

        List<TeslaActivitySegment> items = new ArrayList<>();
        drives(vin, from, to).stream().map(TeslaActivityService::segment).forEach(items::add);
        charges(vin, from, to).stream().map(TeslaActivityService::segment).forEach(items::add);
        idles(vin, from, to).stream().map(TeslaActivityService::segment).forEach(items::add);
        idleService.running(vin).map(idle -> running(idle, to)).ifPresent(items::add);

        List<TeslaActivitySegment> timeline = TeslaActivityTimeline.build(items, from, to);
        return new TeslaActivityResponse(hours, from, to, totals(timeline, from, to),
                round(items.stream().map(TeslaActivitySegment::distanceKm)),
                round(items.stream().map(TeslaActivitySegment::energyAddedKwh)),
                timeline.stream().map(TeslaActivityService::toDto).toList(),
                battery(items, from, to));
    }

    private List<TeslaDrive> drives(String vin, LocalDateTime from, LocalDateTime to) {
        return vin != null
                ? driveRepository.findByVinAndStartedAtLessThanAndEndedAtGreaterThanOrderByStartedAtAsc(vin, to, from)
                : driveRepository.findByStartedAtLessThanAndEndedAtGreaterThanOrderByStartedAtAsc(to, from);
    }

    private List<TeslaCharge> charges(String vin, LocalDateTime from, LocalDateTime to) {
        return vin != null
                ? chargeRepository.findByVinAndStartedAtLessThanAndEndedAtGreaterThanOrderByStartedAtAsc(vin, to, from)
                : chargeRepository.findByStartedAtLessThanAndEndedAtGreaterThanOrderByStartedAtAsc(to, from);
    }

    private List<TeslaIdle> idles(String vin, LocalDateTime from, LocalDateTime to) {
        return vin != null
                ? idleRepository.findByVinAndStartedAtLessThanAndEndedAtGreaterThanOrderByStartedAtAsc(vin, to, from)
                : idleRepository.findByStartedAtLessThanAndEndedAtGreaterThanOrderByStartedAtAsc(to, from);
    }

    private static TeslaActivitySegment segment(TeslaDrive d) {
        return new TeslaActivitySegment(TeslaActivityKind.DRIVING, d.getId(), d.getStartedAt(), d.getEndedAt(),
                false, d.getStartBattery(), d.getEndBattery(), d.getDistanceKm(), null, d.getEndAtHome());
    }

    private static TeslaActivitySegment segment(TeslaCharge c) {
        return new TeslaActivitySegment(TeslaActivityKind.CHARGING, c.getId(), c.getStartedAt(), c.getEndedAt(),
                false, c.getStartBattery(), c.getEndBattery(), null, c.getEnergyAddedKwh(), c.getAtHome());
    }

    private static TeslaActivitySegment segment(TeslaIdle i) {
        return new TeslaActivitySegment(TeslaActivityKind.PARKED, i.getId(), i.getStartedAt(), i.getEndedAt(),
                false, i.getStartBattery(), i.getEndBattery(), null, null, i.getAtHome());
    }

    private static TeslaActivitySegment running(TeslaIdlesResponse.Idle idle, LocalDateTime now) {
        boolean recent = !idle.endedAt().plus(MAX_RUNNING_EXTENSION).isBefore(now);
        return new TeslaActivitySegment(TeslaActivityKind.PARKED, null, idle.startedAt(),
                recent ? now : idle.endedAt(), true, idle.startBattery(), idle.endBattery(), null, null,
                idle.atHome());
    }

    private static List<TeslaActivityResponse.Total> totals(List<TeslaActivitySegment> timeline, LocalDateTime from,
                                                            LocalDateTime to) {
        Map<TeslaActivityKind, Long> seconds = new EnumMap<>(TeslaActivityKind.class);
        timeline.forEach(s -> seconds.merge(s.kind(), Duration.between(s.startedAt(), s.endedAt()).toSeconds(),
                Long::sum));
        long window = Math.max(1, Duration.between(from, to).toSeconds());
        return Arrays.stream(TeslaActivityKind.values())
                .map(kind -> {
                    long s = seconds.getOrDefault(kind, 0L);
                    return new TeslaActivityResponse.Total(kind, Math.round(s / 60.0),
                            (int) Math.round(s * 100.0 / window));
                })
                .toList();
    }

    private static TeslaActivityResponse.Segment toDto(TeslaActivitySegment s) {
        return new TeslaActivityResponse.Segment(s.kind(), s.sourceId(), s.startedAt(), s.endedAt(),
                Math.round(Duration.between(s.startedAt(), s.endedAt()).toSeconds() / 60.0), s.ongoing(),
                s.startBattery(), s.endBattery(), s.distanceKm(), s.energyAddedKwh(), s.atHome());
    }

    /** One point per time inside the window; the later item wins at the same time. */
    private static List<TeslaActivityResponse.BatteryPoint> battery(List<TeslaActivitySegment> items,
                                                                   LocalDateTime from, LocalDateTime to) {
        Map<LocalDateTime, Integer> points = new TreeMap<>();
        items.stream()
                .sorted(Comparator.comparing(TeslaActivitySegment::startedAt))
                .forEach(item -> {
                    put(points, item.startedAt(), item.startBattery(), from, to);
                    put(points, item.endedAt(), item.endBattery(), from, to);
                });
        return points.entrySet().stream()
                .map(e -> new TeslaActivityResponse.BatteryPoint(e.getKey(), e.getValue()))
                .toList();
    }

    private static void put(Map<LocalDateTime, Integer> points, LocalDateTime at, Integer battery,
                            LocalDateTime from, LocalDateTime to) {
        if (at != null && battery != null && !at.isBefore(from) && !at.isAfter(to)) {
            points.put(at, battery);
        }
    }

    private static double round(Stream<Double> values) {
        return Math.round(values.filter(Objects::nonNull).mapToDouble(Double::doubleValue).sum() * 10) / 10.0;
    }
}
