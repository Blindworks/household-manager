package com.household.manager.tesla.sentry;

import com.household.manager.model.entity.TeslaSentry;
import com.household.manager.repository.TeslaSentryRepository;
import com.household.manager.tesla.TeslaVehicleAsleepEvent;
import com.household.manager.tesla.TeslaVehicleRefreshedEvent;
import com.household.manager.tesla.dto.TeslaSentryResponse;
import com.household.manager.tesla.place.TeslaPlaceMatcher;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Sentry mode history of the Tesla. Uses only the regular {@code vehicle_data} poll (no extra Tesla
 * request, never wakes the car): every read and every "asleep" answer goes through
 * {@link TeslaSentryDetector}, finished periods are stored in {@code tesla_sentry}. Recording never
 * throws (the poll must not fail on it).
 */
@Service
@Slf4j
public class TeslaSentryService {

    public static final int DEFAULT_DAYS = 30;
    public static final int MAX_DAYS = 365;
    static final Duration RETENTION = Duration.ofDays(5 * 365);
    /** Under this measured window a rate per hour is mostly rounding of the battery level. */
    static final Duration MIN_RATE_WINDOW = Duration.ofHours(1);

    private final TeslaSentryRepository repository;
    private final Clock clock;
    private final TeslaSentryDetector detector = new TeslaSentryDetector();

    public TeslaSentryService(TeslaSentryRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @EventListener
    public void onRefreshed(TeslaVehicleRefreshedEvent event) {
        try {
            Optional<TeslaDetectedSentry> finished;
            synchronized (detector) {
                finished = detector.update(event.vehicle(), clock.instant(), event.atHome());
            }
            finished.ifPresent(this::store);
        } catch (Exception ex) {
            log.warn("Tesla sentry period not recorded: {}", ex.getMessage());
        }
    }

    @EventListener
    public void onAsleep(TeslaVehicleAsleepEvent event) {
        try {
            Optional<TeslaDetectedSentry> finished;
            synchronized (detector) {
                finished = detector.asleep(event.vin(), event.at());
            }
            finished.ifPresent(this::store);
        } catch (Exception ex) {
            log.warn("Tesla sentry period not recorded: {}", ex.getMessage());
        }
    }

    private void store(TeslaDetectedSentry sentry) {
        TeslaSentryPoint start = sentry.start();
        TeslaSentryPoint last = sentry.lastOn();
        repository.save(TeslaSentry.builder()
                .vin(sentry.vin())
                .startedAt(local(sentry.startedAt()))
                .endedAt(local(sentry.endedAt()))
                .lastOnAt(local(last.at()))
                .latitude(start.latitude() != null ? start.latitude() : last.latitude())
                .longitude(start.longitude() != null ? start.longitude() : last.longitude())
                .atHome(start.atHome() != null ? start.atHome() : last.atHome())
                .startBattery(start.batteryLevel())
                .endBattery(last.batteryLevel())
                .startRangeKm(start.rangeKm())
                .endRangeKm(last.rangeKm())
                .outsideTemp(start.outsideTemp() != null ? start.outsideTemp() : last.outsideTemp())
                .polls(sentry.polls())
                .build());
        log.info("Tesla sentry period recorded: {} → {}", sentry.startedAt(), sentry.endedAt());
    }

    /** Like {@link #sessions(String, int)}, with the saved place of each period. */
    public TeslaSentryResponse sessions(String vin, int days, TeslaPlaceMatcher places) {
        TeslaSentryResponse r = sessions(vin, days);
        return new TeslaSentryResponse(r.days(), r.count(), r.totalMinutes(), r.homeMinutes(), r.awayMinutes(),
                r.totalBatteryUsed(), r.current() == null ? null : r.current().named(places),
                r.sessions().stream().map(s -> s.named(places)).toList());
    }

    /** Periods that started within the last {@code days} days, newest first, plus the running one. */
    public TeslaSentryResponse sessions(String vin, int days) {
        if (days < 1 || days > MAX_DAYS) {
            throw new IllegalArgumentException("Der Zeitraum muss zwischen 1 und " + MAX_DAYS + " Tagen liegen.");
        }
        LocalDateTime from = local(clock.instant()).minusDays(days);
        List<TeslaSentry> rows = vin != null
                ? repository.findByVinAndStartedAtGreaterThanEqualOrderByStartedAtDesc(vin, from)
                : repository.findByStartedAtGreaterThanEqualOrderByStartedAtDesc(from);
        List<TeslaSentryResponse.Session> sessions = rows.stream().map(this::toDto).toList();
        long minutes = sessions.stream().mapToLong(TeslaSentryResponse.Session::durationMinutes).sum();
        long home = sessions.stream().filter(s -> Boolean.TRUE.equals(s.atHome()))
                .mapToLong(TeslaSentryResponse.Session::durationMinutes).sum();
        long away = sessions.stream().filter(s -> Boolean.FALSE.equals(s.atHome()))
                .mapToLong(TeslaSentryResponse.Session::durationMinutes).sum();
        int battery = sessions.stream().mapToInt(s -> s.batteryUsed() == null ? 0 : s.batteryUsed()).sum();
        return new TeslaSentryResponse(days, sessions.size(), minutes, home, away, battery,
                running(vin).orElse(null), sessions);
    }

    /** Deletes periods older than {@link #RETENTION}; returns the number of deleted rows. */
    public int purgeOld() {
        return repository.deleteByStartedAtBefore(local(clock.instant().minus(RETENTION)));
    }

    private Optional<TeslaSentryResponse.Session> running(String vin) {
        Optional<TeslaDetectedSentry> running;
        synchronized (detector) {
            running = detector.current();
        }
        return running.filter(sentry -> vin == null || vin.equalsIgnoreCase(sentry.vin()))
                .map(sentry -> {
                    TeslaSentryPoint start = sentry.start();
                    TeslaSentryPoint last = sentry.lastOn();
                    return session(null, true, local(sentry.startedAt()), local(sentry.endedAt()), local(last.at()),
                            start.latitude() != null ? start.latitude() : last.latitude(),
                            start.longitude() != null ? start.longitude() : last.longitude(),
                            start.atHome() != null ? start.atHome() : last.atHome(),
                            start.batteryLevel(), last.batteryLevel(), start.rangeKm(), last.rangeKm(),
                            start.outsideTemp() != null ? start.outsideTemp() : last.outsideTemp(), sentry.polls());
                });
    }

    private TeslaSentryResponse.Session toDto(TeslaSentry s) {
        return session(s.getId(), false, s.getStartedAt(), s.getEndedAt(), s.getLastOnAt(), s.getLatitude(),
                s.getLongitude(), s.getAtHome(), s.getStartBattery(), s.getEndBattery(), s.getStartRangeKm(),
                s.getEndRangeKm(), s.getOutsideTemp(), s.getPolls());
    }

    private static TeslaSentryResponse.Session session(Long id, boolean ongoing, LocalDateTime startedAt,
                                                       LocalDateTime endedAt, LocalDateTime lastOnAt, Double latitude,
                                                       Double longitude, Boolean atHome, Integer startBattery,
                                                       Integer endBattery, Double startRangeKm, Double endRangeKm,
                                                       Double outsideTemp, int polls) {
        long minutes = Math.max(0, Duration.between(startedAt, endedAt).toMinutes());
        Integer batteryUsed = startBattery != null && endBattery != null
                ? Math.max(0, startBattery - endBattery) : null;
        Double rangeUsed = startRangeKm != null && endRangeKm != null
                ? Math.round(Math.max(0, startRangeKm - endRangeKm) * 10) / 10.0 : null;
        Duration window = Duration.between(startedAt, lastOnAt);
        Double perHour = batteryUsed != null && window.compareTo(MIN_RATE_WINDOW) >= 0
                ? Math.round(batteryUsed * 3600.0 / window.getSeconds() * 10) / 10.0 : null;
        return new TeslaSentryResponse.Session(id, ongoing, startedAt, endedAt, lastOnAt, minutes, latitude,
                longitude, atHome, startBattery, endBattery, batteryUsed, rangeUsed, perHour, outsideTemp, polls, null);
    }

    private LocalDateTime local(Instant instant) {
        return LocalDateTime.ofInstant(instant, clock.getZone()).withNano(0);
    }
}
