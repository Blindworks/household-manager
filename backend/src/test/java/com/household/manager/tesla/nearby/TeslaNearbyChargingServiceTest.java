package com.household.manager.tesla.nearby;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.household.manager.tesla.TeslaSource;
import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.TeslaVehicleSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.function.BiFunction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeslaNearbyChargingServiceTest {

    private final TeslaVehicleService vehicleService = mock(TeslaVehicleService.class);
    private final TeslaVehicleSource source = mock(TeslaVehicleSource.class);
    private final MutableClock clock = new MutableClock(Instant.parse("2026-11-30T17:00:00Z"));
    private TeslaNearbyChargingService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        when(source.kind()).thenReturn(TeslaSource.FLEET);
        when(source.nearbyChargingSites("VIN1")).thenReturn(new ObjectMapper().readTree("""
                {"response":{"superchargers":[{"location":{"lat":50,"long":8},"name":"SC",
                "distance_miles":1,"available_stalls":3,"total_stalls":8}]}}"""));
        when(vehicleService.readFromCar(any())).thenAnswer(invocation ->
                ((BiFunction<TeslaVehicleSource, String, Object>) invocation.getArgument(0)).apply(source, "VIN1"));
        service = new TeslaNearbyChargingService(vehicleService, clock);
    }

    @Test
    void asksTeslaAndReturnsTheSitesInHouseholdTime() {
        TeslaNearbyChargingResponse response = service.find();

        assertThat(response.cached()).isFalse();
        assertThat(response.sites()).extracting(TeslaChargingSite::name).containsExactly("SC");
        assertThat(response.fetchedAt()).hasHour(18);
    }

    @Test
    void reusesTheAnswerWithinAMinuteThenAsksAgain() {
        service.find();
        clock.now = clock.now.plusSeconds(59);
        assertThat(service.find().cached()).isTrue();
        verify(source, times(1)).nearbyChargingSites("VIN1");

        clock.now = clock.now.plusSeconds(2);
        assertThat(service.find().cached()).isFalse();
        verify(source, times(2)).nearbyChargingSites("VIN1");
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("Europe/Berlin");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
