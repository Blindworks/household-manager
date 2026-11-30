package com.household.manager.tesla.weather;

import com.household.manager.entitystate.EntityStateService;
import com.household.manager.entitystate.EntityStateUpdate;
import com.household.manager.systemlog.SystemJobMonitor;
import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.place.TeslaPlaceMatcher;
import com.household.manager.tesla.place.TeslaPlaceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeslaWeatherServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T06:20:00Z");

    private final BrightSkyWeatherClient client = mock(BrightSkyWeatherClient.class);
    private final TeslaVehicleService vehicleService = mock(TeslaVehicleService.class);
    private final TeslaWeatherSettingsService settingsService = mock(TeslaWeatherSettingsService.class);
    private final TeslaPlaceService placeService = mock(TeslaPlaceService.class);
    private final EntityStateService entityStateService = mock(EntityStateService.class);
    private final SystemJobMonitor jobMonitor = mock(SystemJobMonitor.class);
    private MutableClock clock;
    private TeslaWeatherService service;

    @BeforeEach
    void setUp() throws Exception {
        clock = new MutableClock(NOW);
        service = new TeslaWeatherService(client, vehicleService, settingsService, placeService, entityStateService,
                jobMonitor, clock);
        when(settingsService.current()).thenReturn(new TeslaWeatherSettingsService.Values(true, 3.0));
        when(vehicleService.isConfigured()).thenReturn(true);
        when(vehicleService.currentVehicle()).thenReturn(car(50.2, 8.75));
        when(placeService.matcher()).thenReturn(TeslaPlaceMatcher.EMPTY);
        when(client.fetch(anyDouble(), anyDouble(), any())).thenAnswer(inv ->
                withPosition(BrightSkyWeatherParserTest.fixture(inv.getArgument(2)),
                        inv.getArgument(0), inv.getArgument(1)));
    }

    @Test
    void reportsFrostAndRainEntities() {
        service.tick();

        ArgumentCaptor<EntityStateUpdate> captor = ArgumentCaptor.forClass(EntityStateUpdate.class);
        verify(entityStateService, times(2)).reportState(captor.capture());
        EntityStateUpdate frost = captor.getAllValues().get(0);
        assertThat(frost.entityId()).isEqualTo("binary_sensor.tesla_vin1_frost");
        assertThat(frost.state()).isEqualTo("on");
        assertThat(frost.attributes()).containsEntry("temperature", 0.4)
                .containsEntry("frostThresholdC", 3.0)
                .containsEntry("stationName", "FRANKFURT/M-FLUGHAFEN");
        EntityStateUpdate rain = captor.getAllValues().get(1);
        assertThat(rain.entityId()).isEqualTo("binary_sensor.tesla_vin1_rain");
        assertThat(rain.state()).isEqualTo("off");
        assertThat(rain.attributes()).containsEntry("rainExpectedAt", "2026-12-01T09:00:00");
    }

    @Test
    void readsAgainOnlyWhenOldOrMoved() throws Exception {
        service.tick();
        clock.now = NOW.plusSeconds(10 * 60);
        when(vehicleService.currentVehicle()).thenReturn(car(50.205, 8.75));
        service.tick();
        verify(client, times(1)).fetch(anyDouble(), anyDouble(), any());

        when(vehicleService.currentVehicle()).thenReturn(car(50.3, 8.75));
        service.tick();
        verify(client, times(2)).fetch(anyDouble(), anyDouble(), any());

        clock.now = NOW.plusSeconds(45 * 60);
        service.tick();
        verify(client, times(3)).fetch(anyDouble(), anyDouble(), any());
    }

    @Test
    void unavailableAfterThreeFailuresWithAttributesKept() throws Exception {
        service.tick();
        org.mockito.Mockito.doThrow(new IOException("down")).when(client).fetch(anyDouble(), anyDouble(), any());
        clock.now = NOW.plusSeconds(31 * 60);
        service.tick();
        service.tick();
        verify(entityStateService, never()).reportState(org.mockito.ArgumentMatchers.argThat(
                u -> "unavailable".equals(u.state())));
        service.tick();

        ArgumentCaptor<EntityStateUpdate> captor = ArgumentCaptor.forClass(EntityStateUpdate.class);
        verify(entityStateService, atLeastOnce()).reportState(captor.capture());
        List<EntityStateUpdate> unavailable = captor.getAllValues().stream()
                .filter(u -> "unavailable".equals(u.state())).toList();
        assertThat(unavailable).hasSize(2);
        assertThat(unavailable.get(0).attributes()).containsKey("temperature");
        verify(jobMonitor, atLeastOnce()).reportFailure(org.mockito.ArgumentMatchers.contains("down"));
    }

    @Test
    void disabledReadsNothingAndIsInactive() throws Exception {
        when(settingsService.current()).thenReturn(new TeslaWeatherSettingsService.Values(false, 3.0));

        service.tick();

        verify(client, never()).fetch(anyDouble(), anyDouble(), any());
        verify(jobMonitor).reportInactive("Wetter am Auto ausgeschaltet");
        assertThat(service.view().enabled()).isFalse();
    }

    @Test
    void noPositionReadsNothing() throws Exception {
        when(vehicleService.currentVehicle()).thenReturn(car(null, null));

        service.tick();

        verify(client, never()).fetch(anyDouble(), anyDouble(), any());
        assertThat(service.view().available()).isFalse();
    }

    @Test
    void viewShowsCurrentForecastAndStation() {
        service.tick();

        var view = service.view();

        assertThat(view.available()).isTrue();
        assertThat(view.stationName()).isEqualTo("FRANKFURT/M-FLUGHAFEN");
        assertThat(view.stationDistanceKm()).isEqualTo(16.5);
        assertThat(view.current().temperature()).isEqualTo(0.4);
        assertThat(view.frost()).isTrue();
        assertThat(view.stale()).isFalse();
        assertThat(view.hours()).hasSize(4);
        assertThat(view.days()).hasSize(2);
    }

    private static TeslaWeatherSnapshot withPosition(TeslaWeatherSnapshot s, double lat, double lon) {
        return new TeslaWeatherSnapshot(s.fetchedAt(), lat, lon, s.hours(), s.stations());
    }

    private static TeslaVehicleSnapshot car(Double lat, Double lon) {
        return new TeslaVehicleSnapshot("VIN1", "Model Y", "online", 80, 300.0, 80, "Disconnected", false, null,
                null, null, null, false, true, false, false, false, 18.0, 2.0, lat, lon, null, "modely", null, null,
                null, NOW, null, null, null, null);
    }

    private static final class MutableClock extends Clock {
        Instant now;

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
