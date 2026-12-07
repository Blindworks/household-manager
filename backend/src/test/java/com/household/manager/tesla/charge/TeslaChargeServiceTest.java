package com.household.manager.tesla.charge;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import com.household.manager.model.entity.TeslaCharge;
import com.household.manager.repository.TeslaChargeRepository;
import com.household.manager.tesla.TeslaChargeDetails;
import com.household.manager.tesla.TeslaVehicleRefreshedEvent;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.dto.TeslaChargesResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeslaChargeServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-30T18:00:00Z");
    private final TeslaChargeRepository repository = mock(TeslaChargeRepository.class);
    private final Clock clock = Clock.fixed(NOW, ZoneId.of("Europe/Berlin"));
    private final TeslaChargeService service = new TeslaChargeService(repository, new JsonMapper(), clock);

    @Test
    void storesAFinishedSessionInLocalTime() {
        service.onRefreshed(new TeslaVehicleRefreshedEvent(state("Charging", 50, 11.04, 2.004, 0), true));
        service.onRefreshed(new TeslaVehicleRefreshedEvent(state("Complete", 80, null, 22.456, 60), true));

        ArgumentCaptor<TeslaCharge> saved = ArgumentCaptor.forClass(TeslaCharge.class);
        verify(repository).save(saved.capture());
        TeslaCharge charge = saved.getValue();
        assertThat(charge.getStartedAt()).isEqualTo(LocalDateTime.of(2026, 11, 30, 19, 0));
        assertThat(charge.getEndedAt()).isEqualTo(LocalDateTime.of(2026, 11, 30, 20, 0));
        assertThat(charge.getEnergyAddedKwh()).isEqualTo(22.46);
        assertThat(charge.getMaxPowerKw()).isEqualTo(11.0);
        assertThat(charge.getAtHome()).isTrue();
        assertThat(charge.getCurve()).isEqualTo("[[1796061600,50,11.04]]");
    }

    @Test
    void aRepositoryErrorDoesNotEscape() {
        when(repository.save(any())).thenThrow(new RuntimeException("db down"));
        service.onRefreshed(new TeslaVehicleRefreshedEvent(state("Charging", 50, 11.0, 2.0, 0), true));
        service.onRefreshed(new TeslaVehicleRefreshedEvent(state("Complete", 60, null, 8.0, 30), true));
        verify(repository).save(any());
    }

    @Test
    void listsSessionsWithTotalsAndKmSinceTheLastCharge() {
        TeslaCharge newer = row(2L, LocalDateTime.of(2026, 11, 29, 18, 0), 1100.0, 30.0);
        TeslaCharge older = row(1L, LocalDateTime.of(2026, 11, 20, 18, 0), 1000.0, 10.0);
        when(repository.findByVinAndStartedAtGreaterThanEqualOrderByStartedAtDesc(eq("VIN"), any()))
                .thenReturn(List.of(newer, older));
        when(repository.findFirstByVinAndStartedAtBeforeOrderByStartedAtDesc(eq("VIN"), any()))
                .thenReturn(Optional.empty());

        TeslaChargesResponse response = service.charges("VIN", 30);

        assertThat(response.count()).isEqualTo(2);
        assertThat(response.totalEnergyKwh()).isEqualTo(40.0);
        assertThat(response.charges().get(0).kmSinceLastCharge()).isEqualTo(100.0);
        assertThat(response.charges().get(0).batteryAdded()).isEqualTo(30);
        assertThat(response.charges().get(0).durationMinutes()).isEqualTo(90);
        assertThat(response.charges().get(1).kmSinceLastCharge()).isNull();
    }

    @Test
    void rejectsAPeriodOutOfRange() {
        assertThatThrownBy(() -> service.charges("VIN", 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.charges("VIN", 366)).isInstanceOf(IllegalArgumentException.class);
    }

    private static TeslaCharge row(long id, LocalDateTime start, double odometer, double energy) {
        return TeslaCharge.builder().id(id).vin("VIN").startedAt(start).endedAt(start.plusMinutes(90))
                .odometerKm(odometer).startBattery(50).endBattery(80).energyAddedKwh(energy).polls(4).build();
    }

    private static TeslaVehicleSnapshot state(String chargingState, int battery, Double power, Double energy, int minutes) {
        return TeslaVehicleSnapshot.builder()
                .vin("VIN").chargingState(chargingState).pluggedIn(true).batteryLevel(battery).chargerPowerKw(power)
                .charge(TeslaChargeDetails.builder().energyAddedKwh(energy).build())
                .latitude(50.18).longitude(8.73).measuredAt(NOW.plusSeconds(minutes * 60L)).build();
    }
}
