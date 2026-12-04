package com.household.manager.meterschedule;

import com.household.manager.audit.AuditService;
import com.household.manager.dto.MeterReadingRequest;
import com.household.manager.entitystate.EntityStateService;
import com.household.manager.model.entity.EntityState;
import com.household.manager.model.entity.MeterReading;
import com.household.manager.model.entity.MeterType;
import com.household.manager.repository.MeterReadingRepository;
import com.household.manager.service.MeterReadingService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MeterReadingRoutineServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private static final String SENSOR = MeterReadingScheduleSettings.DEFAULT_ELECTRICITY_ENTITY_ID;

    private final MeterReadingScheduleSettingsService settingsService = mock(MeterReadingScheduleSettingsService.class);
    private final MeterReadingService meterReadingService = mock(MeterReadingService.class);
    private final MeterReadingRepository repository = mock(MeterReadingRepository.class);
    private final EntityStateService entityStateService = mock(EntityStateService.class);
    private final AuditService audit = mock(AuditService.class);

    private MeterReadingRoutineService serviceAt(LocalDateTime now) {
        when(settingsService.current()).thenReturn(MeterReadingScheduleSettings.defaults());
        Clock clock = Clock.fixed(now.atZone(ZONE).toInstant(), ZONE);
        return new MeterReadingRoutineService(settingsService, meterReadingService, repository,
                entityStateService, audit, clock);
    }

    private void sensor(String state, LocalDateTime updatedAt) {
        EntityState entity = new EntityState();
        entity.setEntityId(SENSOR);
        entity.setState(state);
        entity.setLastUpdated(updatedAt);
        when(entityStateService.getByEntityId(SENSOR)).thenReturn(Optional.of(entity));
    }

    @Test
    void recordsTheElectricityReadingFromTheSensorAtTheDueTime() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 4, 9, 0, 30);
        MeterReadingRoutineService service = serviceAt(now);
        sensor("23456.789", now.minusMinutes(1));

        assertThat(service.recordElectricityIfDue()).isEqualTo(MeterReadingRoutineService.AutoOutcome.RECORDED);

        ArgumentCaptor<MeterReadingRequest> request = ArgumentCaptor.forClass(MeterReadingRequest.class);
        verify(meterReadingService).createMeterReading(request.capture());
        assertThat(request.getValue().getMeterType()).isEqualTo(MeterType.ELECTRICITY);
        assertThat(request.getValue().getReadingValue()).isEqualByComparingTo("23456.79");
        assertThat(request.getValue().getReadingDate()).isEqualTo(now);
    }

    @Test
    void doesNothingBeforeTheDueTimeOrOnAnotherDay() {
        assertThat(serviceAt(LocalDateTime.of(2026, 12, 4, 8, 59)).recordElectricityIfDue())
                .isEqualTo(MeterReadingRoutineService.AutoOutcome.NOT_DUE);
        assertThat(serviceAt(LocalDateTime.of(2026, 12, 5, 10, 0)).recordElectricityIfDue())
                .isEqualTo(MeterReadingRoutineService.AutoOutcome.NOT_DUE);
        verify(meterReadingService, never()).createMeterReading(any());
    }

    @Test
    void doesNothingWhenTheReadingAlreadyExists() {
        MeterReadingRoutineService service = serviceAt(LocalDateTime.of(2026, 12, 4, 11, 0));
        when(repository.existsByMeterTypeAndReadingDateGreaterThanEqual(
                MeterType.ELECTRICITY, LocalDateTime.of(2026, 12, 4, 0, 0))).thenReturn(true);

        assertThat(service.recordElectricityIfDue())
                .isEqualTo(MeterReadingRoutineService.AutoOutcome.ALREADY_RECORDED);
        verify(meterReadingService, never()).createMeterReading(any());
    }

    @Test
    void staleSensorIsNotRecorded() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 4, 9, 1);
        MeterReadingRoutineService service = serviceAt(now);
        sensor("23456.7", now.minusHours(2));

        assertThatThrownBy(service::recordElectricityIfDue).isInstanceOf(IllegalStateException.class);
        verify(meterReadingService, never()).createMeterReading(any());
    }

    @Test
    void reminderAsksForGasAndWaterRightAwayAndForElectricityOnlyAfterTheGrace() {
        MeterReadingRoutineService early = serviceAt(LocalDateTime.of(2026, 12, 4, 9, 5));
        when(repository.findByMeterTypeOrderByReadingDateDesc(MeterType.GAS)).thenReturn(List.of(
                MeterReading.builder().meterType(MeterType.GAS).readingValue(new BigDecimal("1234.50")).build()));

        MeterReadingReminder reminder = early.reminder();

        assertThat(reminder.due()).isTrue();
        assertThat(reminder.missing()).containsExactly(MeterType.GAS, MeterType.WATER);
        assertThat(reminder.lastValues()).containsEntry(MeterType.GAS, new BigDecimal("1234.50"));

        MeterReadingReminder late = serviceAt(LocalDateTime.of(2026, 12, 4, 9, 20)).reminder();
        assertThat(late.missing()).containsExactly(MeterType.ELECTRICITY, MeterType.GAS, MeterType.WATER);
    }

    @Test
    void noReminderWhenEverythingIsEntered() {
        MeterReadingRoutineService service = serviceAt(LocalDateTime.of(2026, 12, 6, 12, 0));
        when(repository.existsByMeterTypeAndReadingDateGreaterThanEqual(any(), eq(LocalDateTime.of(2026, 12, 4, 0, 0))))
                .thenReturn(true);

        MeterReadingReminder reminder = service.reminder();

        assertThat(reminder.due()).isFalse();
        assertThat(reminder.missing()).isEmpty();
    }
}
