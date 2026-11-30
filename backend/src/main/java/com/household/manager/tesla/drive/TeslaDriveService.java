package com.household.manager.tesla.drive;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.household.manager.model.entity.TeslaDrive;
import com.household.manager.repository.TeslaDriveRepository;
import com.household.manager.tesla.TeslaVehicleAsleepEvent;
import com.household.manager.tesla.TeslaVehicleRefreshedEvent;
import com.household.manager.tesla.dto.TeslaDrivesResponse;
import com.household.manager.tesla.place.TeslaPlaceMatcher;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Drive tracking of the Tesla. Uses only the regular {@code vehicle_data} poll (no extra Tesla
 * request, never wakes the car): every successful read and every "asleep" answer goes through
 * {@link TeslaDriveDetector}, finished drives are stored in {@code tesla_drive}. With the Fleet
 * API the poll runs at most every 15 minutes, so start/end are coarse and several short drives
 * between two polls become one. Recording never throws (the poll must not fail on it).
 */
@Service
@Slf4j
public class TeslaDriveService {

    public static final int DEFAULT_DAYS = 30;
    public static final int MAX_DAYS = 365;
    static final Duration RETENTION = Duration.ofDays(5 * 365);
    private static final TypeReference<List<double[]>> ROUTE_TYPE = new TypeReference<>() { };

    private final TeslaDriveRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final TeslaDriveDetector detector = new TeslaDriveDetector();

    public TeslaDriveService(TeslaDriveRepository repository, ObjectMapper objectMapper, Clock clock) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @EventListener
    public void onRefreshed(TeslaVehicleRefreshedEvent event) {
        try {
            synchronized (detector) {
                detector.update(event.vehicle(), clock.instant(), event.atHome()).ifPresent(this::store);
            }
        } catch (Exception ex) {
            log.warn("Tesla drive not recorded: {}", ex.getMessage());
        }
    }

    @EventListener
    public void onAsleep(TeslaVehicleAsleepEvent event) {
        synchronized (detector) {
            detector.asleep(event.vin(), event.at());
        }
    }

    private String routeJson(TeslaDetectedDrive drive) {
        try {
            return objectMapper.writeValueAsString(drive.route());
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IllegalStateException("Route not serializable", ex);
        }
    }

    private void store(TeslaDetectedDrive drive) {
        TeslaDrivePoint start = drive.start();
        TeslaDrivePoint end = drive.end();
        repository.save(TeslaDrive.builder()
                .vin(drive.vin())
                .startedAt(local(start.at()))
                .endedAt(local(end.at()))
                .startLatitude(start.latitude())
                .startLongitude(start.longitude())
                .endLatitude(end.latitude())
                .endLongitude(end.longitude())
                .startAtHome(start.atHome())
                .endAtHome(end.atHome())
                .startOdometerKm(start.odometerKm())
                .endOdometerKm(end.odometerKm())
                .distanceKm(drive.distanceKm())
                .startBattery(start.batteryLevel())
                .endBattery(end.batteryLevel())
                .startRangeKm(start.rangeKm())
                .endRangeKm(end.rangeKm())
                .outsideTemp(average(start.outsideTemp(), end.outsideTemp()))
                .maxSpeedKmh(drive.maxSpeedKmh())
                .observed(drive.observed())
                .route(routeJson(drive))
                .build());
        log.info("Tesla drive recorded: {} km, {} → {}", drive.distanceKm(), start.at(), end.at());
    }

    /** Like {@link #drives(String, int)}, with the saved places at start and end. */
    public TeslaDrivesResponse drives(String vin, int days, TeslaPlaceMatcher places) {
        TeslaDrivesResponse r = drives(vin, days);
        return new TeslaDrivesResponse(r.days(), r.count(), r.totalDistanceKm(),
                r.drives().stream().map(d -> d.named(places)).toList());
    }

    /** Drives that started within the last {@code days} days, newest first. */
    public TeslaDrivesResponse drives(String vin, int days) {
        if (days < 1 || days > MAX_DAYS) {
            throw new IllegalArgumentException("Der Zeitraum muss zwischen 1 und " + MAX_DAYS + " Tagen liegen.");
        }
        LocalDateTime from = local(clock.instant()).minusDays(days);
        List<TeslaDrive> rows = vin != null
                ? repository.findByVinAndStartedAtGreaterThanEqualOrderByStartedAtDesc(vin, from)
                : repository.findByStartedAtGreaterThanEqualOrderByStartedAtDesc(from);
        List<TeslaDrivesResponse.Drive> drives = rows.stream().map(this::toDto).toList();
        double total = Math.round(drives.stream().mapToDouble(TeslaDrivesResponse.Drive::distanceKm).sum() * 10) / 10.0;
        return new TeslaDrivesResponse(days, drives.size(), total, drives);
    }

    /** Deletes drives older than {@link #RETENTION}; returns the number of deleted rows. */
    public int purgeOld() {
        return repository.deleteByStartedAtBefore(local(clock.instant().minus(RETENTION)));
    }

    private TeslaDrivesResponse.Drive toDto(TeslaDrive d) {
        Integer batteryUsed = d.getStartBattery() != null && d.getEndBattery() != null
                ? d.getStartBattery() - d.getEndBattery() : null;
        Double rangeUsed = d.getStartRangeKm() != null && d.getEndRangeKm() != null
                ? Math.round((d.getStartRangeKm() - d.getEndRangeKm()) * 10) / 10.0 : null;
        return new TeslaDrivesResponse.Drive(d.getId(), d.getStartedAt(), d.getEndedAt(),
                d.getStartLatitude(), d.getStartLongitude(), d.getEndLatitude(), d.getEndLongitude(),
                d.getStartAtHome(), d.getEndAtHome(), d.getDistanceKm(), d.getEndOdometerKm(),
                d.getStartBattery(), d.getEndBattery(), batteryUsed, rangeUsed, d.getOutsideTemp(),
                d.getMaxSpeedKmh(), d.isObserved(), route(d.getRoute()), null, null);
    }

    private List<double[]> route(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, ROUTE_TYPE);
        } catch (Exception ex) {
            log.warn("Tesla drive route not readable: {}", ex.getMessage());
            return List.of();
        }
    }

    private static Double average(Double a, Double b) {
        if (a == null) {
            return b;
        }
        if (b == null) {
            return a;
        }
        return Math.round((a + b) / 2 * 10) / 10.0;
    }

    private LocalDateTime local(Instant instant) {
        return LocalDateTime.ofInstant(instant, clock.getZone()).withNano(0);
    }
}
