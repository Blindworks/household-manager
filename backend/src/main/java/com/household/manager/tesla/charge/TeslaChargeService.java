package com.household.manager.tesla.charge;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.household.manager.model.entity.TeslaCharge;
import com.household.manager.repository.TeslaChargeRepository;
import com.household.manager.tesla.TeslaVehicleAsleepEvent;
import com.household.manager.tesla.TeslaVehicleRefreshedEvent;
import com.household.manager.tesla.dto.TeslaChargesResponse;
import com.household.manager.tesla.place.TeslaPlaceMatcher;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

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
 */
@Service
@Slf4j
public class TeslaChargeService {

    public static final int DEFAULT_DAYS = 30;
    public static final int MAX_DAYS = 365;
    static final Duration RETENTION = Duration.ofDays(5 * 365);

    private final TeslaChargeRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final TeslaChargeDetector detector = new TeslaChargeDetector();

    public TeslaChargeService(TeslaChargeRepository repository, ObjectMapper objectMapper, Clock clock) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @EventListener
    public void onRefreshed(TeslaVehicleRefreshedEvent event) {
        try {
            Optional<TeslaDetectedCharge> finished;
            synchronized (detector) {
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
                finished = detector.asleep(event.vin(), event.at());
            }
            finished.ifPresent(this::store);
        } catch (Exception ex) {
            log.warn("Tesla charge not recorded: {}", ex.getMessage());
        }
    }

    private void store(TeslaDetectedCharge charge) {
        TeslaChargePoint start = charge.start();
        TeslaChargePoint end = charge.end();
        repository.save(TeslaCharge.builder()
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
                .build());
        log.info("Tesla charge recorded: {} kWh, {} → {}", charge.energyAddedKwh(), charge.startedAt(), charge.endedAt());
    }

    /** Like {@link #charges(String, int)}, with the saved place of each session. */
    public TeslaChargesResponse charges(String vin, int days, TeslaPlaceMatcher places) {
        TeslaChargesResponse r = charges(vin, days);
        return new TeslaChargesResponse(r.days(), r.count(), r.totalEnergyKwh(),
                r.charges().stream().map(c -> c.named(places)).toList());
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
                null, null, null, null, null, null, null);
    }

    private String curveJson(List<Number[]> curve) {
        try {
            return objectMapper.writeValueAsString(curve);
        } catch (JsonProcessingException ex) {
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
