package com.household.manager.tesla.idle;

import com.household.manager.model.entity.TeslaIdle;
import com.household.manager.repository.TeslaIdleRepository;
import com.household.manager.tesla.TeslaVehicleAsleepEvent;
import com.household.manager.tesla.TeslaVehicleRefreshedEvent;
import com.household.manager.tesla.dto.TeslaIdlesResponse;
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
 * Idle tracking (parking periods and phantom drain) of the Tesla. Uses only the regular
 * {@code vehicle_data} poll (no extra Tesla request, never wakes the car): every read and every
 * "asleep" answer goes through {@link TeslaIdleDetector}, finished periods are stored in
 * {@code tesla_idle}. Recording never throws (the poll must not fail on it).
 */
@Service
@Slf4j
public class TeslaIdleService {

    public static final int DEFAULT_DAYS = 30;
    public static final int MAX_DAYS = 365;
    static final Duration RETENTION = Duration.ofDays(5 * 365);
    /** Under this measured window a rate per day is mostly rounding of the battery level. */
    static final Duration MIN_RATE_WINDOW = Duration.ofHours(1);

    private final TeslaIdleRepository repository;
    private final Clock clock;
    private final TeslaIdleDetector detector = new TeslaIdleDetector();

    public TeslaIdleService(TeslaIdleRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @EventListener
    public void onRefreshed(TeslaVehicleRefreshedEvent event) {
        try {
            Optional<TeslaDetectedIdle> finished;
            synchronized (detector) {
                finished = detector.update(event.vehicle(), clock.instant(), event.atHome());
            }
            finished.ifPresent(this::store);
        } catch (Exception ex) {
            log.warn("Tesla idle not recorded: {}", ex.getMessage());
        }
    }

    @EventListener
    public void onAsleep(TeslaVehicleAsleepEvent event) {
        try {
            synchronized (detector) {
                detector.asleep(event.vin(), event.at());
            }
        } catch (Exception ex) {
            log.warn("Tesla idle not updated: {}", ex.getMessage());
        }
    }

    private void store(TeslaDetectedIdle idle) {
        TeslaIdlePoint start = idle.start();
        TeslaIdlePoint end = idle.end();
        repository.save(TeslaIdle.builder()
                .vin(idle.vin())
                .startedAt(local(idle.startedAt()))
                .endedAt(local(idle.endedAt()))
                .measuredUntil(local(end.at()))
                .latitude(start.latitude() != null ? start.latitude() : end.latitude())
                .longitude(start.longitude() != null ? start.longitude() : end.longitude())
                .atHome(start.atHome() != null ? start.atHome() : end.atHome())
                .startBattery(start.batteryLevel())
                .endBattery(end.batteryLevel())
                .startRangeKm(start.rangeKm())
                .endRangeKm(end.rangeKm())
                .asleepMinutes(idle.asleepSeconds() / 60)
                .pluggedIn(idle.pluggedIn())
                .sentryUsed(idle.sentryUsed())
                .climateUsed(idle.climateUsed())
                .outsideTemp(start.outsideTemp() != null ? start.outsideTemp() : end.outsideTemp())
                .polls(idle.polls())
                .build());
        log.info("Tesla idle recorded: {} → {}, {} % → {} %", idle.startedAt(), idle.endedAt(),
                start.batteryLevel(), end.batteryLevel());
    }

    /** Like {@link #idles(String, int)}, with the saved place of each period. */
    public TeslaIdlesResponse idles(String vin, int days, TeslaPlaceMatcher places) {
        TeslaIdlesResponse r = idles(vin, days);
        return new TeslaIdlesResponse(r.days(), r.count(), r.totalMinutes(), r.totalBatteryLost(),
                r.totalRangeLostKm(), r.current() == null ? null : r.current().named(places),
                r.idles().stream().map(i -> i.named(places)).toList());
    }

    /** Periods that started within the last {@code days} days, newest first, plus the running one. */
    public TeslaIdlesResponse idles(String vin, int days) {
        if (days < 1 || days > MAX_DAYS) {
            throw new IllegalArgumentException("Der Zeitraum muss zwischen 1 und " + MAX_DAYS + " Tagen liegen.");
        }
        LocalDateTime from = local(clock.instant()).minusDays(days);
        List<TeslaIdle> rows = vin != null
                ? repository.findByVinAndStartedAtGreaterThanEqualOrderByStartedAtDesc(vin, from)
                : repository.findByStartedAtGreaterThanEqualOrderByStartedAtDesc(from);
        List<TeslaIdlesResponse.Idle> idles = rows.stream().map(this::toDto).toList();
        long minutes = idles.stream().mapToLong(TeslaIdlesResponse.Idle::durationMinutes).sum();
        int battery = idles.stream().mapToInt(i -> i.batteryLost() == null ? 0 : i.batteryLost()).sum();
        double range = Math.round(idles.stream()
                .mapToDouble(i -> i.rangeLostKm() == null ? 0 : i.rangeLostKm()).sum() * 10) / 10.0;
        return new TeslaIdlesResponse(days, idles.size(), minutes, battery, range, running(vin).orElse(null), idles);
    }

    /** Deletes periods older than {@link #RETENTION}; returns the number of deleted rows. */
    public int purgeOld() {
        return repository.deleteByStartedAtBefore(local(clock.instant().minus(RETENTION)));
    }

    /** The parking period still running for this VIN (any VIN when {@code null}), from memory. */
    public Optional<TeslaIdlesResponse.Idle> running(String vin) {
        Optional<TeslaDetectedIdle> running;
        synchronized (detector) {
            running = detector.current();
        }
        return running.filter(idle -> vin == null || vin.equalsIgnoreCase(idle.vin()))
                .map(idle -> {
                    TeslaIdlePoint start = idle.start();
                    TeslaIdlePoint end = idle.end();
                    return idle(null, true, local(idle.startedAt()), local(idle.endedAt()), local(end.at()),
                            start.latitude() != null ? start.latitude() : end.latitude(),
                            start.longitude() != null ? start.longitude() : end.longitude(),
                            start.atHome() != null ? start.atHome() : end.atHome(),
                            start.batteryLevel(), end.batteryLevel(), start.rangeKm(), end.rangeKm(),
                            idle.asleepSeconds() / 60, idle.pluggedIn(), idle.sentryUsed(), idle.climateUsed(),
                            start.outsideTemp() != null ? start.outsideTemp() : end.outsideTemp(), idle.polls());
                });
    }

    private TeslaIdlesResponse.Idle toDto(TeslaIdle i) {
        return idle(i.getId(), false, i.getStartedAt(), i.getEndedAt(), i.getMeasuredUntil(), i.getLatitude(),
                i.getLongitude(), i.getAtHome(), i.getStartBattery(), i.getEndBattery(), i.getStartRangeKm(),
                i.getEndRangeKm(), i.getAsleepMinutes(), i.isPluggedIn(), i.isSentryUsed(), i.isClimateUsed(),
                i.getOutsideTemp(), i.getPolls());
    }

    private static TeslaIdlesResponse.Idle idle(Long id, boolean ongoing, LocalDateTime startedAt,
                                                LocalDateTime endedAt, LocalDateTime measuredUntil, Double latitude,
                                                Double longitude, Boolean atHome, Integer startBattery,
                                                Integer endBattery, Double startRangeKm, Double endRangeKm,
                                                long asleepMinutes, boolean pluggedIn, boolean sentryUsed,
                                                boolean climateUsed, Double outsideTemp, int polls) {
        long minutes = Math.max(0, Duration.between(startedAt, endedAt).toMinutes());
        Integer batteryLost = startBattery != null && endBattery != null
                ? Math.max(0, startBattery - endBattery) : null;
        Double rangeLost = startRangeKm != null && endRangeKm != null
                ? Math.round(Math.max(0, startRangeKm - endRangeKm) * 10) / 10.0 : null;
        Duration window = Duration.between(startedAt, measuredUntil);
        Double perDay = batteryLost != null && window.compareTo(MIN_RATE_WINDOW) >= 0
                ? Math.round(batteryLost * 86_400.0 / window.getSeconds() * 10) / 10.0 : null;
        int asleepPercent = minutes == 0 ? 0 : (int) Math.min(100, Math.round(asleepMinutes * 100.0 / minutes));
        return new TeslaIdlesResponse.Idle(id, ongoing, startedAt, endedAt, measuredUntil, minutes, latitude,
                longitude, atHome, startBattery, endBattery, batteryLost, startRangeKm, endRangeKm, rangeLost, perDay,
                asleepPercent, pluggedIn, sentryUsed, climateUsed, outsideTemp, polls, null);
    }

    private LocalDateTime local(Instant instant) {
        return LocalDateTime.ofInstant(instant, clock.getZone()).withNano(0);
    }
}
