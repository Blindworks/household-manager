package com.household.manager.tesla;

import com.household.manager.audit.AuditService;
import com.household.manager.tesla.climate.TeslaClimateAction;
import com.household.manager.tesla.climate.TeslaClimateCommand;
import com.household.manager.tesla.climate.TeslaSeat;
import com.household.manager.entitystate.EntityStateService;
import com.household.manager.entitystate.EntityStateUpdate;
import com.household.manager.tesla.dto.TeslaStatusResponse;
import com.household.manager.tractive.TractiveHomeSettings;
import com.household.manager.tractive.TractiveHomeSettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeslaVehicleServiceTest {

    private static final String VIN = "5YJ3E7EB2NF000001";

    private final TeslaProperties properties = new TeslaProperties();
    private final TeslaSettingsService settings = mock(TeslaSettingsService.class);
    private final TessieApiClient client = mock(TessieApiClient.class);
    private final com.household.manager.tesla.fleet.FleetVehicleSource fleet =
            mock(com.household.manager.tesla.fleet.FleetVehicleSource.class);
    private final EntityStateService entityStateService = mock(EntityStateService.class);
    private final TractiveHomeSettingsService home = mock(TractiveHomeSettingsService.class);
    private final AuditService audit = mock(AuditService.class);
    private final com.household.manager.tesla.place.TeslaPlaceService places =
            mock(com.household.manager.tesla.place.TeslaPlaceService.class);
    private final com.household.manager.tesla.commandlog.TeslaCommandLogService commandLog =
            mock(com.household.manager.tesla.commandlog.TeslaCommandLogService.class);
    private final TeslaLastStateStore lastStateStore = mock(TeslaLastStateStore.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-27T08:00:00Z"), ZoneId.of("Europe/Berlin"));

    private TeslaVehicleService service;

    @BeforeEach
    void setUp() {
        service = new TeslaVehicleService(properties, settings,
                List.of(new TessieVehicleSource(client, settings), fleet), new TeslaEntityMapper(),
                entityStateService, home, audit, mock(com.household.manager.tesla.tires.TeslaTirePressureService.class), places, clock, event -> { }, commandLog, lastStateStore);
        when(places.matcher()).thenReturn(com.household.manager.tesla.place.TeslaPlaceMatcher.EMPTY);
        when(fleet.kind()).thenReturn(TeslaSource.FLEET);
        when(settings.current()).thenReturn(new TeslaSettings("token", null, 5));
        when(settings.activePolling()).thenReturn(new TeslaActivePolling(2, 5));
        when(client.listVehicles("token")).thenReturn(List.of(new TeslaVehicleSummary(VIN, "Blitz")));
        when(home.getSettings()).thenReturn(new TractiveHomeSettings(50.18, 8.73, 50, 300, 60, 40, "Zuhause"));
    }

    @Test
    void ohneTokenNichtKonfiguriert() {
        when(settings.current()).thenReturn(new TeslaSettings(null, null, 5));

        assertThat(service.status().configured()).isFalse();
        assertThatThrownBy(service::refresh).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void abrufMeldetEntitaetenUndZuhause() {
        when(client.getState("token", VIN)).thenReturn(snapshot(true));

        service.refresh();

        TeslaStatusResponse status = service.status();
        assertThat(status.vehicle().batteryLevel()).isEqualTo(55);
        assertThat(status.vehicle().atHome()).isTrue();
        ArgumentCaptor<EntityStateUpdate> captor = ArgumentCaptor.forClass(EntityStateUpdate.class);
        verify(entityStateService, atLeastOnce()).reportState(captor.capture());
        assertThat(captor.getAllValues()).extracting(EntityStateUpdate::entityId).contains(
                "sensor.tesla_5yj3e7eb2nf000001_battery",
                "sensor.tesla_5yj3e7eb2nf000001_range",
                "sensor.tesla_5yj3e7eb2nf000001_charging",
                "lock.tesla_5yj3e7eb2nf000001");
    }

    @Test
    void fehlerBehaeltLetztenStandUndMeldetUnavailable() {
        when(client.getState("token", VIN)).thenReturn(snapshot(true))
                .thenThrow(new TeslaException("Tessie nicht erreichbar"));
        service.refresh();

        assertThatThrownBy(service::refresh).isInstanceOf(TeslaException.class);

        TeslaStatusResponse status = service.status();
        assertThat(status.vehicle()).isNotNull();
        assertThat(status.error()).contains("nicht erreichbar");
        ArgumentCaptor<EntityStateUpdate> captor = ArgumentCaptor.forClass(EntityStateUpdate.class);
        verify(entityStateService, atLeastOnce()).reportState(captor.capture());
        assertThat(captor.getAllValues()).filteredOn(u -> "unavailable".equals(u.state()))
                .allSatisfy(u -> assertThat(u.attributes()).isNotEmpty())
                .hasSize(13);
    }

    @Test
    void befehlWirdAusgefuehrtAuditiertUndNachgeladen() {
        when(client.getState("token", VIN)).thenReturn(snapshot(false));

        service.execute(TeslaCommand.UNLOCK);

        var order = inOrder(client, audit);
        order.verify(client).sendCommand("token", VIN, TeslaCommand.UNLOCK, null);
        order.verify(audit).record(eq("tesla.command"), any());
        order.verify(client).getState("token", VIN);
    }

    @Test
    void ladelimitWirdMitWertGesendetUndAuditiert() {
        when(client.getState("token", VIN)).thenReturn(snapshot(false));

        service.execute(TeslaCommand.SET_CHARGE_LIMIT, 90);

        verify(client).sendCommand("token", VIN, TeslaCommand.SET_CHARGE_LIMIT, 90);
        verify(audit).record(eq("tesla.command"), eq("set_charge_limit=90 " + VIN + " via TESSIE"));
        verify(commandLog).record(eq(new com.household.manager.tesla.commandlog.TeslaCommandLogInfo(
                "set_charge_limit", "Ladelimit setzen", "90 %")), eq(VIN), eq(TeslaSource.TESSIE), any(), eq(null));
    }

    @Test
    void gescheiterterBefehlWirdMitFehlerProtokolliertUndNichtAuditiert() {
        org.mockito.Mockito.doThrow(new TeslaException("Das Auto schläft"))
                .when(client).sendCommand("token", VIN, TeslaCommand.LOCK, null);

        assertThatThrownBy(() -> service.execute(TeslaCommand.LOCK)).isInstanceOf(TeslaException.class);

        verify(commandLog).record(any(), eq(VIN), eq(TeslaSource.TESSIE), any(), eq("Das Auto schläft"));
        verify(audit, never()).record(eq("tesla.command"), any());
    }

    @Test
    void ungueltigerWertWirdNichtGesendet() {
        assertThatThrownBy(() -> service.execute(TeslaCommand.SET_CHARGING_AMPS, 0))
                .isInstanceOf(IllegalArgumentException.class);

        verify(client, never()).sendCommand(any(), any(), any(), any());
        verify(commandLog, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    void scheitertNurDasNachladenGiltDerBefehlTrotzdem() {
        when(client.getState("token", VIN)).thenThrow(new TeslaException("weg"));

        TeslaStatusResponse status = service.execute(TeslaCommand.START_CLIMATE);

        assertThat(status.configured()).isTrue();
        verify(audit).record(eq("tesla.command"), any());
    }

    @Test
    void intervallBestimmtFaelligkeit() {
        when(client.getState("token", VIN)).thenReturn(snapshot(true));
        assertThat(service.isDue()).isTrue();

        service.refresh();

        assertThat(service.isDue()).isFalse();
    }

    @Test
    void fleetSchlafendesAutoBehaeltStandOhneUnavailable() {
        useFleet();
        when(fleet.fetchState(VIN)).thenReturn(snapshot(true))
                .thenThrow(new TeslaVehicleAsleepException("schläft"));
        service.refresh();

        service.refresh();

        TeslaStatusResponse status = service.status();
        assertThat(status.error()).isNull();
        assertThat(status.vehicle().vehicleState()).isEqualTo("asleep");
        assertThat(status.vehicle().batteryLevel()).isEqualTo(55);
        ArgumentCaptor<EntityStateUpdate> captor = ArgumentCaptor.forClass(EntityStateUpdate.class);
        verify(entityStateService, atLeastOnce()).reportState(captor.capture());
        assertThat(captor.getAllValues()).noneMatch(u -> "unavailable".equals(u.state()));
    }

    @Test
    void fleetFragtHoechstensViertelstuendlichOhneTelemetrie() {
        useFleet();
        when(settings.current()).thenReturn(new TeslaSettings(null, null, 1, null, TeslaSource.FLEET));
        when(fleet.fetchState(VIN)).thenReturn(snapshot(true));
        service.refresh();

        assertThat(service.isDue()).isFalse();
    }

    @Test
    void fleetPollsFasterWhileDriving() {
        useFleet();
        when(settings.current()).thenReturn(new TeslaSettings(null, null, 15, null, TeslaSource.FLEET));
        when(fleet.fetchState(VIN)).thenReturn(snapshot(true).toBuilder().shiftState("D").build());

        service.refresh();

        assertThat(service.currentPollInterval()).isEqualTo(java.time.Duration.ofMinutes(2));
        assertThat(service.pollInterval()).isEqualTo(java.time.Duration.ofMinutes(15));
    }

    @Test
    void fleetPollsFasterWhileCharging() {
        useFleet();
        when(settings.current()).thenReturn(new TeslaSettings(null, null, 15, null, TeslaSource.FLEET));
        when(fleet.fetchState(VIN)).thenReturn(snapshot(true).toBuilder().chargingState("Charging").build());

        service.refresh();

        assertThat(service.currentPollInterval()).isEqualTo(java.time.Duration.ofMinutes(5));
    }

    @Test
    void fleetPollsFasterWhileFinishedAndPluggedIn() {
        useFleet();
        when(settings.current()).thenReturn(new TeslaSettings(null, null, 15, null, TeslaSource.FLEET));
        when(fleet.fetchState(VIN)).thenReturn(snapshot(true).toBuilder().shiftState("P")
                .chargingState("Complete").pluggedIn(true).build());

        service.refresh();

        assertThat(service.currentPollInterval()).isEqualTo(java.time.Duration.ofMinutes(5));
    }

    @Test
    void parkedCarKeepsRegularInterval() {
        useFleet();
        when(settings.current()).thenReturn(new TeslaSettings(null, null, 15, null, TeslaSource.FLEET));
        when(fleet.fetchState(VIN)).thenReturn(snapshot(true).toBuilder().shiftState("P")
                .chargingState("Disconnected").build());

        service.refresh();

        assertThat(service.currentPollInterval()).isEqualTo(java.time.Duration.ofMinutes(15));
    }

    @Test
    void sleepingCarKeepsRegularIntervalEvenIfLastStateWasDriving() {
        useFleet();
        when(settings.current()).thenReturn(new TeslaSettings(null, null, 15, null, TeslaSource.FLEET));
        when(fleet.fetchState(VIN)).thenReturn(snapshot(true).toBuilder().shiftState("D").build())
                .thenThrow(new TeslaVehicleAsleepException("schläft"));
        service.refresh();

        service.refresh();

        assertThat(service.currentPollInterval()).isEqualTo(java.time.Duration.ofMinutes(15));
    }

    @Test
    void activeIntervalNeverLongerThanRegular() {
        when(settings.activePolling()).thenReturn(new TeslaActivePolling(10, 10));
        when(client.getState("token", VIN)).thenReturn(snapshot(true).toBuilder().shiftState("D").build());

        service.refresh();

        assertThat(service.currentPollInterval()).isEqualTo(java.time.Duration.ofMinutes(5));
    }

    @Test
    void telemetrieWirdNurFuerDasGewaehlteAutoUebernommen() {
        useFleet();
        when(settings.current()).thenReturn(new TeslaSettings(null, VIN, 5, null, TeslaSource.FLEET));

        service.applyTelemetry("OTHERVIN000000000", s -> s.toBuilder().batteryLevel(10).build());
        assertThat(service.currentVehicle()).isNull();

        service.applyTelemetry(VIN, s -> s.toBuilder().batteryLevel(42).locked(true).build());

        assertThat(service.currentVehicle().batteryLevel()).isEqualTo(42);
        assertThat(service.lastTelemetryAt()).isEqualTo(clock.instant());
    }

    @Test
    void telemetrieWirdBeiTessieIgnoriert() {
        service.applyTelemetry(VIN, s -> s.toBuilder().batteryLevel(42).build());

        assertThat(service.currentVehicle()).isNull();
    }

    @Test
    void openingCommandsAreRefusedWhileDriving() {
        when(client.getState("token", VIN)).thenReturn(snapshot(true).toBuilder().shiftState("D").build());
        service.refresh();

        assertThatThrownBy(() -> service.execute(TeslaCommand.OPEN_FRUNK))
                .isInstanceOf(IllegalStateException.class);
        verify(client, never()).sendCommand(any(), any(), eq(TeslaCommand.OPEN_FRUNK), any());
    }

    @Test
    void klimaBefehlGehtValidiertAnDieFleetQuelle() {
        useFleet();
        when(fleet.fetchState(VIN)).thenReturn(snapshot(true));

        service.executeClimate(new TeslaClimateCommand(TeslaClimateAction.SET_TEMPERATURE,
                null, null, 21.3, null, null, null));

        ArgumentCaptor<TeslaClimateCommand> captor = ArgumentCaptor.forClass(TeslaClimateCommand.class);
        verify(fleet).sendClimateCommand(eq(VIN), captor.capture());
        assertThat(captor.getValue().driverTemp()).isEqualTo(21.5);
        assertThat(captor.getValue().passengerTemp()).isEqualTo(21.5);
        verify(audit).record(eq("tesla.climate"), any());
    }

    @Test
    void klimaBefehlMitTessieWirdAbgelehnt() {
        assertThatThrownBy(() -> service.executeClimate(new TeslaClimateCommand(
                TeslaClimateAction.STEERING_WHEEL_HEATER, null, null, null, null, true, null)))
                .isInstanceOf(IllegalStateException.class);
        verify(audit, org.mockito.Mockito.never()).record(any(), any());
    }

    @Test
    void ungueltigerKlimaBefehlSendetNichts() {
        useFleet();

        assertThatThrownBy(() -> service.executeClimate(new TeslaClimateCommand(
                TeslaClimateAction.SEAT_HEATER, TeslaSeat.FRONT_LEFT, 4, null, null, null, null)))
                .isInstanceOf(IllegalArgumentException.class);
        verify(fleet, org.mockito.Mockito.never()).sendClimateCommand(any(), any());
    }

    @Test
    void sleepingCarWithoutStateIsFlaggedAsleep() {
        useFleet();
        when(fleet.fetchState(VIN)).thenThrow(new TeslaVehicleAsleepException("schläft"));

        service.refresh();

        TeslaStatusResponse status = service.status();
        assertThat(status.vehicle()).isNull();
        assertThat(status.asleep()).isTrue();
    }

    @Test
    void sleepingCarAfterRestartShowsTheLastStoredState() {
        useFleet();
        Instant storedAt = Instant.parse("2026-11-27T06:00:00Z");
        when(lastStateStore.load()).thenReturn(java.util.Optional.of(
                new TeslaLastStateStore.StoredState(snapshot(true), storedAt, true)));
        when(fleet.fetchState(VIN)).thenThrow(new TeslaVehicleAsleepException("schläft"));

        service.refresh();

        TeslaStatusResponse status = service.status();
        assertThat(status.asleep()).isTrue();
        assertThat(status.error()).isNull();
        assertThat(status.vehicle().batteryLevel()).isEqualTo(55);
        assertThat(status.vehicle().vehicleState()).isEqualTo("asleep");
    }

    @Test
    void storedStateOfAnotherCarIsIgnored() {
        useFleet();
        when(lastStateStore.load()).thenReturn(java.util.Optional.of(new TeslaLastStateStore.StoredState(
                snapshot(true).toBuilder().vin("OTHERVIN").build(), Instant.parse("2026-11-27T06:00:00Z"), true)));
        when(fleet.fetchState(VIN)).thenThrow(new TeslaVehicleAsleepException("schläft"));

        service.refresh();

        assertThat(service.status().vehicle()).isNull();
    }

    @Test
    void successfulReadIsStored() {
        when(client.getState("token", VIN)).thenReturn(snapshot(true));

        service.refresh();

        verify(lastStateStore).save(eq(snapshot(true)), any(), any());
    }

    @Test
    void wakeUpWakesTheCarLogsAuditsAndReloads() {
        useFleet();
        when(fleet.fetchState(VIN)).thenThrow(new TeslaVehicleAsleepException("schläft"))
                .thenReturn(snapshot(true));
        service.refresh();

        TeslaStatusResponse status = service.wakeUp();

        var order = inOrder(fleet, audit);
        order.verify(fleet).wakeUp(VIN);
        order.verify(audit).record(eq("tesla.wake"), eq("wake_up " + VIN + " via FLEET"));
        order.verify(fleet).fetchState(VIN);
        verify(commandLog).record(eq(com.household.manager.tesla.commandlog.TeslaCommandLogInfo.wakeUp()),
                eq(VIN), eq(TeslaSource.FLEET), any(), eq(null));
        assertThat(status.asleep()).isNull();
        assertThat(status.vehicle().batteryLevel()).isEqualTo(55);
    }

    @Test
    void sleepingCarWithoutAnyKnownStateIsWokenOnceToFillTheTile() {
        useFleet();
        when(fleet.fetchState(VIN)).thenThrow(new TeslaVehicleAsleepException("schläft"))
                .thenReturn(snapshot(true));
        service.refresh();

        service.bootstrapLastStateIfMissing();
        service.bootstrapLastStateIfMissing();

        verify(fleet, org.mockito.Mockito.times(1)).wakeUp(VIN);
        verify(lastStateStore).save(eq(snapshot(true)), any(), any());
        assertThat(service.status().vehicle().batteryLevel()).isEqualTo(55);
    }

    @Test
    void bootstrapWakesOnlyOncePerProcessEvenWhenTheWakeFails() {
        useFleet();
        when(fleet.fetchState(VIN)).thenThrow(new TeslaVehicleAsleepException("schläft"));
        org.mockito.Mockito.doThrow(new TeslaException("weg")).when(fleet).wakeUp(VIN);
        service.refresh();

        service.bootstrapLastStateIfMissing();
        service.refresh();
        service.bootstrapLastStateIfMissing();

        verify(fleet, org.mockito.Mockito.times(1)).wakeUp(VIN);
    }

    @Test
    void bootstrapDoesNotWakeWhenAStoredStateWasRestored() {
        useFleet();
        when(lastStateStore.load()).thenReturn(java.util.Optional.of(
                new TeslaLastStateStore.StoredState(snapshot(true), Instant.parse("2026-11-27T06:00:00Z"), true)));
        when(fleet.fetchState(VIN)).thenThrow(new TeslaVehicleAsleepException("schläft"));
        service.refresh();

        service.bootstrapLastStateIfMissing();

        verify(fleet, org.mockito.Mockito.never()).wakeUp(any());
    }

    @Test
    void bootstrapDoesNotWakeAnAwakeCar() {
        when(client.getState("token", VIN)).thenReturn(snapshot(true));
        service.refresh();

        service.bootstrapLastStateIfMissing();

        verify(client, org.mockito.Mockito.never()).wake(any(), any());
    }

    @Test
    void wakeUpWithTessieCallsTessieWake() {
        when(client.getState("token", VIN)).thenReturn(snapshot(true));

        service.wakeUp();

        verify(client).wake("token", VIN);
        verify(audit).record(eq("tesla.wake"), eq("wake_up " + VIN + " via TESSIE"));
    }

    private void useFleet() {
        when(settings.current()).thenReturn(new TeslaSettings(null, null, 5, null, TeslaSource.FLEET));
        when(fleet.isConfigured()).thenReturn(true);
        when(fleet.listVehicles()).thenReturn(List.of(new TeslaVehicleSummary(VIN, "Blitz")));
    }

    private static TeslaVehicleSnapshot snapshot(boolean locked) {
        return new TeslaVehicleSnapshot(VIN, "Blitz", "online", 55, 275.7, 80, "Charging", true, 11.0, 95,
                false, null, true, locked, null, false, false, 6.5, 2.0, 50.1801, 8.7301, null, "model3",
                "PearlWhite", null, null, Instant.parse("2026-11-27T07:59:00Z"), null, null, null, null);
    }

    @Test
    void readFromFleetUsesTheFleetApiEvenWhileTessieIsTheActiveSource() {
        when(settings.current()).thenReturn(new TeslaSettings("token", null, 5));
        when(fleet.isConfigured()).thenReturn(true);
        when(fleet.listVehicles()).thenReturn(List.of(new TeslaVehicleSummary(VIN, "Model 3")));

        String result = service.readFromFleet((source, vin) -> source == fleet ? vin : "wrong");

        assertThat(result).isEqualTo(VIN);
        verify(client, never()).listVehicles(any());
    }

    @Test
    void readFromFleetRefusesWhenTheFleetApiIsNotConnected() {
        when(settings.current()).thenReturn(new TeslaSettings("token", VIN, 5));
        when(fleet.isConfigured()).thenReturn(false);

        assertThatThrownBy(() -> service.readFromFleet((source, vin) -> vin))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Tesla direkt");
    }

}
