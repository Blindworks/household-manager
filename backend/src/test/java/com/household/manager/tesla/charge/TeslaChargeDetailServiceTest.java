package com.household.manager.tesla.charge;

import com.household.manager.exception.ResourceNotFoundException;
import com.household.manager.model.entity.TeslaCharge;
import com.household.manager.model.entity.TeslaStatePoint;
import com.household.manager.repository.TeslaChargeRepository;
import com.household.manager.repository.TeslaStatePointRepository;
import com.household.manager.tesla.dto.TeslaChargeDetailResponse;
import com.household.manager.tesla.state.TeslaVehicleStateKind;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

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
import static org.mockito.Mockito.when;

class TeslaChargeDetailServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 18, 18, 0);
    private static final LocalDateTime END = START.plusHours(2);

    private final TeslaChargeRepository chargeRepository = mock(TeslaChargeRepository.class);
    private final TeslaStatePointRepository pointRepository = mock(TeslaStatePointRepository.class);
    private final TeslaChargeDetailService service = new TeslaChargeDetailService(chargeRepository, pointRepository,
            new JsonMapper(), Clock.fixed(Instant.parse("2026-12-19T08:00:00Z"), ZONE));

    @Test
    void derivesCurveAndAcEfficiencyFromTheReads() {
        when(chargeRepository.findById(5L)).thenReturn(Optional.of(charge(false, null)));
        // 11 kW three-phase (car reports 2 phases): 11.04 kWh input and 10 kWh added per hour, read every 15 min.
        List<TeslaStatePoint> reads = new java.util.ArrayList<>();
        reads.add(point(START.minusMinutes(10), "Stopped", 40, 0.0, 0.0));
        for (int i = 0; i <= 8; i++) {
            reads.add(point(START.plusMinutes(15L * i), "Charging", 40 + 4 * i, 11.0, 2.5 * i));
        }
        when(pointRepository.findByVinAndRecordedAtGreaterThanEqualAndRecordedAtLessThanEqualOrderByRecordedAtAscIdAsc(
                eq("VIN1"), any(), any())).thenReturn(reads);

        TeslaChargeDetailResponse r = service.detail(5L);

        assertThat(r.samples()).hasSize(9);
        assertThat(r.samples().get(1).powerKw()).isEqualTo(11.0);
        assertThat(r.averagePowerKw()).isEqualTo(10.0);
        assertThat(r.rangePerHourKm()).isEqualTo(60.0);
        assertThat(r.phases()).isEqualTo(3);
        assertThat(r.averageVoltage()).isEqualTo(230);
        assertThat(r.averageCurrent()).isEqualTo(16);
        assertThat(r.measuredInputKwh()).isEqualTo(22.08);
        assertThat(r.efficiencyPercent()).isEqualTo(91.0);
        assertThat(r.outsideTempStart()).isEqualTo(3.0);
    }

    @Test
    void dcSessionsHaveNoEfficiency() {
        when(chargeRepository.findById(5L)).thenReturn(Optional.of(charge(true, null)));
        when(pointRepository.findByVinAndRecordedAtGreaterThanEqualAndRecordedAtLessThanEqualOrderByRecordedAtAscIdAsc(
                eq("VIN1"), any(), any())).thenReturn(List.of(
                point(START, "Charging", 20, 150.0, 0.0),
                point(END, "Charging", 80, 60.0, 45.0)));

        TeslaChargeDetailResponse r = service.detail(5L);

        assertThat(r.efficiencyPercent()).isNull();
        assertThat(r.measuredInputKwh()).isNull();
        assertThat(r.samples()).hasSize(2);
    }

    @Test
    void readsTooFarApartGiveNoEfficiency() {
        when(chargeRepository.findById(5L)).thenReturn(Optional.of(charge(false, null)));
        when(pointRepository.findByVinAndRecordedAtGreaterThanEqualAndRecordedAtLessThanEqualOrderByRecordedAtAscIdAsc(
                eq("VIN1"), any(), any())).thenReturn(List.of(
                point(START, "Charging", 40, 11.0, 0.0),
                point(END, "Charging", 70, 11.0, 20.0)));

        assertThat(service.detail(5L).efficiencyPercent()).isNull();
    }

    @Test
    void sessionsWithoutStoredReadsUseTheStoredCurve() {
        long start = START.atZone(ZONE).toEpochSecond();
        when(chargeRepository.findById(5L)).thenReturn(Optional.of(
                charge(false, "[[" + start + ",40,11],[" + (start + 3600) + ",55,null]]")));
        when(pointRepository.findByVinAndRecordedAtGreaterThanEqualAndRecordedAtLessThanEqualOrderByRecordedAtAscIdAsc(
                eq("VIN1"), any(), any())).thenReturn(List.of());

        TeslaChargeDetailResponse r = service.detail(5L);

        assertThat(r.samples()).hasSize(2);
        assertThat(r.samples().get(0).at()).isEqualTo(START);
        assertThat(r.samples().get(0).powerKw()).isEqualTo(11.0);
        assertThat(r.samples().get(1).batteryLevel()).isEqualTo(55);
        assertThat(r.samples().get(1).powerKw()).isNull();
        assertThat(r.efficiencyPercent()).isNull();
    }

    @Test
    void unknownChargeIsNotFound() {
        when(chargeRepository.findById(9L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.detail(9L)).isInstanceOf(ResourceNotFoundException.class);
    }

    private static TeslaCharge charge(boolean dc, String curve) {
        return TeslaCharge.builder().id(5L).vin("VIN1").startedAt(START).endedAt(END).startBattery(40).endBattery(70)
                .energyAddedKwh(20.0).rangeAddedKm(120.0).fastCharger(dc).curve(curve).build();
    }

    private static TeslaStatePoint point(LocalDateTime at, String chargingState, int battery, double power,
                                         double added) {
        String snapshot = "{\"charge\":{\"chargerVoltage\":230,\"chargerActualCurrent\":16,\"chargerPhases\":2,"
                + "\"energyAddedKwh\":" + added + "}}";
        return TeslaStatePoint.builder().vin("VIN1").recordedAt(at).measuredAt(at)
                .state("Charging".equals(chargingState) ? TeslaVehicleStateKind.CHARGING : TeslaVehicleStateKind.ONLINE)
                .chargingState(chargingState).batteryLevel(battery).chargerPowerKw(power).outsideTemp(3.0)
                .snapshot(snapshot).build();
    }
}
