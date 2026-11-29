package com.household.manager.tesla.tires;

import com.household.manager.entitystate.EntityStateUpdate;
import com.household.manager.model.entity.TeslaTirePressureReading;
import com.household.manager.repository.TeslaTirePressureReadingRepository;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.dto.TeslaTiresResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeslaTirePressureServiceTest {

    private static final String VIN = "5YJ3E7EB2NF000001";
    private static final Instant NOW = Instant.parse("2026-11-29T12:00:00Z");

    private final TeslaTirePressureReadingRepository repository = mock(TeslaTirePressureReadingRepository.class);
    private final TeslaTireSettingsService settings = mock(TeslaTireSettingsService.class);
    private final Clock clock = Clock.fixed(NOW, ZoneId.of("Europe/Berlin"));
    private TeslaTirePressureService service;

    @BeforeEach
    void setUp() {
        service = new TeslaTirePressureService(repository, settings, clock);
        when(settings.lowPressureBar()).thenReturn(2.6);
    }

    @Test
    void lowMeansBelowThresholdOrTeslaWarning() {
        TeslaTirePressure tires = new TeslaTirePressure(2.9, 2.5, 2.6, 2.9, 2.9, 2.9, Set.of(TirePosition.RR), null);

        assertThat(TeslaTirePressureService.lowTires(tires, 2.6))
                .containsExactly(TirePosition.FR, TirePosition.RR);
    }

    @Test
    void entitiesCarryPressuresAndLowFlag() {
        List<EntityStateUpdate> updates = service.entities(snapshot(tires(2.9, 2.5, null, 2.9, NOW)));

        assertThat(updates).extracting(EntityStateUpdate::entityId).containsExactly(
                "sensor.tesla_5yj3e7eb2nf000001_tire_pressure_fl",
                "sensor.tesla_5yj3e7eb2nf000001_tire_pressure_fr",
                "sensor.tesla_5yj3e7eb2nf000001_tire_pressure_rr",
                "binary_sensor.tesla_5yj3e7eb2nf000001_tire_pressure_low");
        EntityStateUpdate low = updates.get(3);
        assertThat(low.state()).isEqualTo("on");
        assertThat(low.attributes()).containsEntry("lowTires", List.of("FR"));
        assertThat(updates.get(0).attributes()).containsEntry("unit", "bar");
    }

    @Test
    void noPressuresNoEntities() {
        assertThat(service.entities(snapshot(null))).isEmpty();
    }

    @Test
    void sameTpmsReadingIsNotStoredTwice() {
        Instant measured = NOW.minusSeconds(3600);
        when(repository.findTopByVinOrderByRecordedAtDesc(VIN)).thenReturn(Optional.of(reading(
                LocalDateTime.ofInstant(measured, clock.getZone()), 2.9)));

        service.record(VIN, tires(2.9, 2.9, 2.9, 2.9, measured));

        verify(repository, never()).save(any());
    }

    @Test
    void changedValueIsStored() {
        when(repository.findTopByVinOrderByRecordedAtDesc(VIN)).thenReturn(Optional.of(reading(
                LocalDateTime.ofInstant(NOW.minusSeconds(600), clock.getZone()), 2.9)));

        service.record(VIN, tires(2.8, 2.9, 2.9, 2.9, NOW));

        verify(repository).save(any());
    }

    @Test
    void unchangedValueIsStoredAtMostHourly() {
        when(repository.findTopByVinOrderByRecordedAtDesc(VIN)).thenReturn(Optional.of(reading(
                LocalDateTime.ofInstant(NOW.minusSeconds(600), clock.getZone()), 2.9)));

        service.record(VIN, tires(2.9, 2.9, 2.9, 2.9, NOW));

        verify(repository, never()).save(any());
    }

    @Test
    void recordNeverThrows() {
        when(repository.findTopByVinOrderByRecordedAtDesc(VIN)).thenThrow(new IllegalStateException("db down"));

        service.record(VIN, tires(2.9, 2.9, 2.9, 2.9, NOW));
    }

    @Test
    void viewFallsBackToLastStoredPoint() {
        when(repository.findTopByOrderByRecordedAtDesc()).thenReturn(Optional.of(reading(
                LocalDateTime.of(2026, 11, 28, 18, 0), 2.5)));

        TeslaTiresResponse view = service.view(null);

        assertThat(view.frontLeft()).isEqualTo(2.5);
        assertThat(view.lowTires()).containsExactly("FL", "FR", "RL", "RR");
        assertThat(view.measuredAt()).isEqualTo(LocalDateTime.of(2026, 11, 28, 18, 0));
    }

    private static TeslaTirePressure tires(Double fl, Double fr, Double rl, Double rr, Instant at) {
        return new TeslaTirePressure(fl, fr, rl, rr, 2.9, 2.9, Set.of(), at);
    }

    private static TeslaVehicleSnapshot snapshot(TeslaTirePressure tires) {
        return TeslaVehicleSnapshot.builder().vin(VIN).displayName("Blitz").tirePressure(tires).build();
    }

    private static TeslaTirePressureReading reading(LocalDateTime at, double value) {
        return TeslaTirePressureReading.builder().vin(VIN).recordedAt(at)
                .frontLeft(value).frontRight(value).rearLeft(value).rearRight(value).build();
    }
}
