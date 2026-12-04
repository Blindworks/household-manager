package com.household.manager.meterschedule;

import com.household.manager.audit.AuditService;
import com.household.manager.dto.MeterReadingRequest;
import com.household.manager.entitystate.EntityStateService;
import com.household.manager.model.entity.EntityState;
import com.household.manager.model.entity.MeterReading;
import com.household.manager.model.entity.MeterType;
import com.household.manager.repository.MeterReadingRepository;
import com.household.manager.service.MeterReadingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Weekly meter reading routine: records the electricity reading from its sensor at the due
 * time and tells the app which meters still have to be entered by hand.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MeterReadingRoutineService {

    /** A sensor value older than this is not recorded. */
    static final Duration MAX_VALUE_AGE = Duration.ofMinutes(30);

    /** With automatic electricity, the electricity meter is only asked for after this delay. */
    static final Duration ELECTRICITY_GRACE = Duration.ofMinutes(15);

    private final MeterReadingScheduleSettingsService settingsService;
    private final MeterReadingService meterReadingService;
    private final MeterReadingRepository meterReadingRepository;
    private final EntityStateService entityStateService;
    private final AuditService auditService;
    private final Clock clock;

    /** Outcome of {@link #recordElectricityIfDue()}. */
    public enum AutoOutcome { DISABLED, NOT_DUE, ALREADY_RECORDED, RECORDED }

    /**
     * Records the electricity reading when the routine is due today and no electricity reading
     * exists since the due day began. Only on the due day itself: a later day would label an
     * old week with today's value.
     *
     * @throws IllegalStateException when the sensor value is missing, stale or not a number
     * @throws IllegalArgumentException when the meter reading service rejects the value
     */
    public synchronized AutoOutcome recordElectricityIfDue() {
        MeterReadingScheduleSettings settings = settingsService.current();
        if (!settings.autoElectricity()) {
            return AutoOutcome.DISABLED;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime dueAt = MeterReadingSchedule.latestDue(now, settings);
        if (!dueAt.toLocalDate().equals(now.toLocalDate())) {
            return AutoOutcome.NOT_DUE;
        }
        if (hasReadingSince(MeterType.ELECTRICITY, dueAt)) {
            return AutoOutcome.ALREADY_RECORDED;
        }
        ElectricityMeterValue current = electricityValue(settings, now);
        if (!current.usable()) {
            throw new IllegalStateException(current.problem());
        }
        MeterReadingRequest request = MeterReadingRequest.builder()
                .meterType(MeterType.ELECTRICITY)
                .readingValue(current.value())
                .readingDate(now.truncatedTo(ChronoUnit.SECONDS))
                .notes("Automatisch aus " + current.entityId())
                .build();
        meterReadingService.createMeterReading(request);
        auditService.record("meter-reading.auto", "ELECTRICITY " + current.value().toPlainString()
                + " from " + current.entityId());
        log.info("Recorded electricity meter reading {} kWh from {}", current.value(), current.entityId());
        return AutoOutcome.RECORDED;
    }

    /** Open reminder at this moment; never throws for a missing sensor. */
    public MeterReadingReminder reminder() {
        MeterReadingScheduleSettings settings = settingsService.current();
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime dueAt = MeterReadingSchedule.latestDue(now, settings);
        List<MeterType> missing = new ArrayList<>();
        boolean electricityAsked = !settings.autoElectricity()
                || !now.isBefore(dueAt.plus(ELECTRICITY_GRACE));
        if (electricityAsked && !hasReadingSince(MeterType.ELECTRICITY, dueAt)) {
            missing.add(MeterType.ELECTRICITY);
        }
        if (settings.remindGas() && !hasReadingSince(MeterType.GAS, dueAt)) {
            missing.add(MeterType.GAS);
        }
        if (settings.remindWater() && !hasReadingSince(MeterType.WATER, dueAt)) {
            missing.add(MeterType.WATER);
        }
        Map<MeterType, BigDecimal> lastValues = new EnumMap<>(MeterType.class);
        for (MeterType type : missing) {
            latestReading(type).ifPresent(reading -> lastValues.put(type, reading.getReadingValue()));
        }
        return new MeterReadingReminder(!missing.isEmpty(), dueAt, List.copyOf(missing), lastValues);
    }

    /** Current value of the configured electricity sensor (admin page). */
    public ElectricityMeterValue electricityValue() {
        return electricityValue(settingsService.current(), LocalDateTime.now(clock));
    }

    ElectricityMeterValue electricityValue(MeterReadingScheduleSettings settings, LocalDateTime now) {
        String entityId = settings.electricityEntityId();
        EntityState entity = entityStateService.getByEntityId(entityId).orElse(null);
        if (entity == null) {
            return new ElectricityMeterValue(entityId, null, null, false,
                    "Sensor " + entityId + " existiert nicht");
        }
        BigDecimal value = parse(entity.getState());
        LocalDateTime updatedAt = entity.getLastUpdated();
        if (value == null) {
            return new ElectricityMeterValue(entityId, null, updatedAt, false,
                    "Sensor " + entityId + " meldet keinen Zahlenwert (" + entity.getState() + ")");
        }
        if (updatedAt == null || Duration.between(updatedAt, now).compareTo(MAX_VALUE_AGE) > 0) {
            return new ElectricityMeterValue(entityId, value, updatedAt, false,
                    "Sensor " + entityId + " ist veraltet");
        }
        return new ElectricityMeterValue(entityId, value, updatedAt, true, null);
    }

    /**
     * Readings count from the start of the due day: a reading entered a little before the due
     * time on the same day is this week's reading too.
     */
    private boolean hasReadingSince(MeterType type, LocalDateTime dueAt) {
        return meterReadingRepository.existsByMeterTypeAndReadingDateGreaterThanEqual(
                type, dueAt.toLocalDate().atStartOfDay());
    }

    private Optional<MeterReading> latestReading(MeterType type) {
        return meterReadingRepository.findByMeterTypeOrderByReadingDateDesc(type).stream().findFirst();
    }

    private static BigDecimal parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            BigDecimal value = new BigDecimal(raw.trim()).setScale(2, RoundingMode.HALF_UP);
            return value.signum() > 0 ? value : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
