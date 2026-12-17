package com.household.manager.laundry;

import com.household.manager.audit.AuditActor;
import com.household.manager.audit.AuditActorContext;
import com.household.manager.entitystate.EntityStateChangedEvent;
import com.household.manager.washerdryer.MachineMode;
import com.household.manager.washerdryer.WasherDryerDetector;
import com.household.manager.washerdryer.WasherDryerSettings;
import com.household.manager.washerdryer.WasherDryerSettingsService;
import com.household.manager.washerdryer.WasherDryerState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LaundryTriggerListenerTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private static final LocalDateTime T0 = LocalDateTime.of(2026, 11, 11, 10, 0);

    private final LaundryProperties properties = new LaundryProperties();
    private final LaundryClimateReader climateReader = mock(LaundryClimateReader.class);
    private final LaundryDryingService service = mock(LaundryDryingService.class);
    private final WasherDryerDetector washerDryer = mock(WasherDryerDetector.class);
    private final WasherDryerSettingsService washerDryerSettings = mock(WasherDryerSettingsService.class);
    private final MutableClock clock = new MutableClock(T0);
    private final LaundryTriggerListener listener =
            new LaundryTriggerListener(properties, climateReader, service, washerDryer, washerDryerSettings, clock);
    private static final String POWER = WasherDryerSettings.DEFAULT_POWER_ENTITY_ID;

    @BeforeEach
    void climate() {
        when(climateReader.current()).thenReturn(Optional.of(new KellerClimate(18.0, 58.9, T0)));
        when(washerDryerSettings.current()).thenReturn(WasherDryerSettings.defaults());
        when(washerDryer.current()).thenReturn(WasherDryerState.off());
    }

    @Test
    void plugPowerCutAfterWashAsks() {
        LocalDateTime finished = T0.minusHours(2);
        when(washerDryer.current()).thenReturn(washerFinishedAt(finished));

        listener.onStateChanged(event(POWER, "0.7", "0.0"));

        verify(service).askAfterWash(LaundryTrigger.SWITCH_OFF, 58.9, finished);
    }

    @Test
    void plugPowerCutLongAfterWashDoesNotAsk() {
        when(washerDryer.current()).thenReturn(washerFinishedAt(T0.minusHours(7)));

        listener.onStateChanged(event(POWER, "0.7", "0.0"));

        verify(service, never()).askAfterWash(any(), anyDouble(), any());
    }

    @Test
    void plugPowerCutAfterDryerDoesNotAsk() {
        when(washerDryer.current()).thenReturn(
                new WasherDryerState(MachineMode.OFF, null, null, MachineMode.DRYER, T0.minusMinutes(30)));

        listener.onStateChanged(event(POWER, "0.7", "0.0"));

        verify(service, never()).askAfterWash(any(), anyDouble(), any());
    }

    @Test
    void powerDroppingToStandbyDoesNotAsk() {
        when(washerDryer.current()).thenReturn(washerFinishedAt(T0.minusMinutes(5)));

        listener.onStateChanged(event(POWER, "45.0", "0.8"));

        verify(service, never()).askAfterWash(any(), anyDouble(), any());
    }

    @Test
    void plugSwitchedOffByFlowDoesNotAskOnPowerCut() {
        when(washerDryer.current()).thenReturn(washerFinishedAt(T0.minusHours(1)));
        AuditActorContext.set(AuditActor.flow(50));
        listener.onStateChanged(event(properties.getSwitchEntity(), "on", "off"));
        AuditActorContext.clear();

        clock.advanceMinutes(1);
        listener.onStateChanged(event(POWER, "0.7", "0.0"));

        verify(service, never()).askAfterWash(any(), anyDouble(), any());
        verify(service, never()).ask(any(), anyDouble());
    }

    private static WasherDryerState washerFinishedAt(LocalDateTime finishedAt) {
        return new WasherDryerState(MachineMode.OFF, null, null, MachineMode.WASHER, finishedAt);
    }

    @AfterEach
    void clearActor() {
        AuditActorContext.clear();
    }

    @Test
    void steckdoseAusFragtMitAktuellerKellerfeuchte() {
        listener.onStateChanged(event(properties.getSwitchEntity(), "on", "off"));

        verify(service).ask(LaundryTrigger.SWITCH_OFF, 58.9);
    }

    @Test
    void steckdoseAusDurchFlowFragtNicht() {
        AuditActorContext.set(AuditActor.flow(14));

        listener.onStateChanged(event(properties.getSwitchEntity(), "on", "off"));

        verify(service, never()).ask(any(), anyDouble());
    }

    @Test
    void dryerFinishedDoesNotAsk() {
        when(washerDryer.isDryerRunOrJustFinished()).thenReturn(true);

        listener.onStateChanged(event(properties.getSwitchEntity(), "on", "off"));
        listener.onStateChanged(event(properties.getFinishedHelper(), "off", "on"));
        clock.advanceMinutes(30);
        listener.onStateChanged(event(properties.getHumidityEntity(), "60", "65"));

        verify(service, never()).ask(any(), anyDouble());
        verify(service, never()).onNewWash();
    }

    @Test
    void steckdoseAusOhneKlimaFragtNicht() {
        when(climateReader.current()).thenReturn(Optional.empty());

        listener.onStateChanged(event(properties.getSwitchEntity(), "on", "off"));

        verify(service, never()).ask(any(), anyDouble());
    }

    @Test
    void fertigUndAnstiegUmDreiPunkteFragt() {
        listener.onStateChanged(event(properties.getFinishedHelper(), "off", "on"));
        clock.advanceMinutes(120);

        listener.onStateChanged(event(properties.getHumidityEntity(), "60", "61.9"));

        verify(service).ask(LaundryTrigger.HUMIDITY_RISE, 58.9);
    }

    @Test
    void anstiegNachDreiStundenFragtNicht() {
        listener.onStateChanged(event(properties.getFinishedHelper(), "off", "on"));
        clock.advanceMinutes(181);

        listener.onStateChanged(event(properties.getHumidityEntity(), "60", "65"));

        verify(service, never()).ask(any(), anyDouble());
    }

    @Test
    void anstiegUnterDreiPunktenFragtNicht() {
        listener.onStateChanged(event(properties.getFinishedHelper(), "off", "on"));

        listener.onStateChanged(event(properties.getHumidityEntity(), "60", "61.8"));

        verify(service, never()).ask(any(), anyDouble());
    }

    @Test
    void fragtNachAnstiegNurEinmalProWaesche() {
        listener.onStateChanged(event(properties.getFinishedHelper(), "off", "on"));
        listener.onStateChanged(event(properties.getHumidityEntity(), "60", "62"));
        listener.onStateChanged(event(properties.getHumidityEntity(), "62", "63"));

        verify(service).ask(LaundryTrigger.HUMIDITY_RISE, 58.9);
    }

    @Test
    void laeuftAnRuftOnNewWashUndVergisstFertig() {
        listener.onStateChanged(event(properties.getFinishedHelper(), "off", "on"));

        listener.onStateChanged(event(properties.getRunningHelper(), "off", "on"));
        listener.onStateChanged(event(properties.getHumidityEntity(), "60", "65"));

        verify(service, org.mockito.Mockito.times(2)).onNewWash();   // fertig und laeuft
        verify(service, never()).ask(any(), anyDouble());
    }

    @Test
    void fertigHebtEineSperreDurchNeinAuf() {
        listener.onStateChanged(event(properties.getFinishedHelper(), "off", "on"));

        verify(service).onNewWash();
    }

    @Test
    void fertigHebtDieSperreAuchOhneKlimaAuf() {
        when(climateReader.current()).thenReturn(Optional.empty());

        listener.onStateChanged(event(properties.getFinishedHelper(), "off", "on"));

        verify(service).onNewWash();
    }

    @Test
    void ausgeschaltetIgnoriertEreignisse() {
        properties.setEnabled(false);

        listener.onStateChanged(event(properties.getSwitchEntity(), "on", "off"));

        verify(service, never()).ask(any(), anyDouble());
    }

    private EntityStateChangedEvent event(String entityId, String oldState, String newState) {
        return new EntityStateChangedEvent(entityId, oldState, newState, Map.of(), LocalDateTime.now(clock));
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(LocalDateTime start) {
            this.now = start.atZone(ZONE).toInstant();
        }

        void advanceMinutes(long minutes) {
            now = now.plusSeconds(minutes * 60);
        }

        @Override
        public ZoneId getZone() {
            return ZONE;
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
