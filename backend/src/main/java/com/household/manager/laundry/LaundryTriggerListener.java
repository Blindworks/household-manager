package com.household.manager.laundry;

import com.household.manager.audit.AuditActor;
import com.household.manager.audit.AuditActorContext;
import com.household.manager.entitystate.EntityStateChangedEvent;
import com.household.manager.washerdryer.MachineMode;
import com.household.manager.washerdryer.WasherDryerDetector;
import com.household.manager.washerdryer.WasherDryerSettingsService;
import com.household.manager.washerdryer.WasherDryerState;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;

/** Entscheidet, wann das Wandtablet fragt, ob Waesche aufgehaengt wurde. Wirft nie. */
@Component
@RequiredArgsConstructor
@Slf4j
public class LaundryTriggerListener {

    private static final String STATE_ON = "on";
    private static final String STATE_OFF = "off";
    private static final String FLOW_ACTOR_PREFIX = "FLOW:";
    /** A plug that is switched off reports exactly 0 W; standby after a wash is 0.5-3 W. */
    private static final double PLUG_OFF_WATTS = 0.05;
    /** Power cut this soon after a flow switched the plug off is that flow, not a person. */
    private static final Duration FLOW_SWITCH_OFF_GRACE = Duration.ofMinutes(5);

    private final LaundryProperties properties;
    private final LaundryClimateReader climateReader;
    private final LaundryDryingService service;
    private final WasherDryerDetector washerDryer;
    private final WasherDryerSettingsService washerDryerSettings;
    private final Clock clock;

    // Last time a flow switched the washer plug off (e.g. standby at night): its power cut is no signal
    private volatile LocalDateTime flowSwitchOffAt;

    // Erinnerung an das letzte "fertig"; Zugriff nur ueber this, Events kommen von mehreren Threads
    private LocalDateTime finishedAt;
    private double finishedHumidity;
    private boolean finishedKnown;

    @EventListener
    public void onStateChanged(EntityStateChangedEvent event) {
        try {
            if (!properties.isEnabled() || event == null || event.entityId() == null) {
                return;
            }
            String id = event.entityId();
            if (id.equals(properties.getSwitchEntity())) {
                onSwitch(event);
            } else if (id.equals(properties.getFinishedHelper())) {
                onFinished(event);
            } else if (id.equals(properties.getRunningHelper())) {
                onRunning(event);
            } else if (id.equals(properties.getHumidityEntity())) {
                onHumidity(event);
            } else if (id.equals(washerDryerSettings.current().powerEntityId())) {
                onPlugPower(event);
            }
        } catch (Exception ex) {
            log.warn("Laundry trigger failed for {}", event == null ? null : event.entityId(), ex);
        }
    }

    private void onSwitch(EntityStateChangedEvent event) {
        if (!STATE_ON.equals(event.oldState()) || !STATE_OFF.equals(event.newState())) {
            return;
        }
        if (isFlowDriven()) {
            flowSwitchOffAt = LocalDateTime.now(clock);
            return;
        }
        if (washerDryer.isDryerRunOrJustFinished()) {
            return;
        }
        climateReader.current().ifPresent(
                climate -> service.ask(LaundryTrigger.SWITCH_OFF, climate.humidity()));
    }

    /**
     * The Meross switch state is not polled, so switching the plug off at the device or in the
     * Meross app never shows up as a switch change. The plug's power reading does: it drops from
     * standby to exactly 0 W. Right after a washer run that is the person in the cellar who has
     * just taken the laundry out.
     */
    private void onPlugPower(EntityStateChangedEvent event) {
        Double before = parse(event.oldState());
        Double after = parse(event.newState());
        if (before == null || after == null || before <= PLUG_OFF_WATTS || after > PLUG_OFF_WATTS) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime flowOff = flowSwitchOffAt;
        if (flowOff != null && !now.isAfter(flowOff.plus(FLOW_SWITCH_OFF_GRACE))) {
            return;
        }
        WasherDryerState machine = washerDryer.current();
        if (machine.mode() != MachineMode.OFF || machine.lastFinished() != MachineMode.WASHER
                || machine.lastFinishedAt() == null
                || now.isAfter(machine.lastFinishedAt().plus(LaundryRules.ASK_EXPIRY))) {
            return;
        }
        LocalDateTime washFinishedAt = machine.lastFinishedAt();
        climateReader.current().ifPresent(
                climate -> service.askAfterWash(LaundryTrigger.SWITCH_OFF, climate.humidity(), washFinishedAt));
    }

    private static Double parse(String state) {
        if (state == null) {
            return null;
        }
        try {
            double value = Double.parseDouble(state.trim());
            return Double.isFinite(value) ? value : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static boolean isFlowDriven() {
        AuditActor actor = AuditActorContext.get();
        return actor != null && actor.name() != null && actor.name().startsWith(FLOW_ACTOR_PREFIX);
    }

    private synchronized void onFinished(EntityStateChangedEvent event) {
        if (!STATE_ON.equals(event.newState())) {
            return;
        }
        // The dryer shares the washer's plug, so the "finished" flow also fires after a dryer run:
        // no laundry was hung up then.
        if (washerDryer.isDryerRunOrJustFinished()) {
            finishedKnown = false;
            return;
        }
        // Ein spaeteres "fertig" ist ein neuer Waschgang: ein frueheres "Nein" sperrt nicht mehr
        service.onNewWash();
        var climate = climateReader.current();
        if (climate.isEmpty()) {
            finishedKnown = false;
            return;
        }
        finishedHumidity = climate.get().humidity();
        finishedAt = LocalDateTime.now(clock);
        finishedKnown = true;
    }

    private synchronized void onRunning(EntityStateChangedEvent event) {
        if (!STATE_ON.equals(event.newState())) {
            return;
        }
        finishedKnown = false;
        service.onNewWash();
    }

    private void onHumidity(EntityStateChangedEvent event) {
        double humidity;
        try {
            humidity = Double.parseDouble(event.newState().trim());
        } catch (RuntimeException ex) {
            return;
        }
        if (!Double.isFinite(humidity)) {
            return;
        }
        double baseline;
        synchronized (this) {
            if (!finishedKnown) {
                return;
            }
            if (LocalDateTime.now(clock).isAfter(finishedAt.plus(LaundryRules.RISE_WINDOW))) {
                finishedKnown = false;
                return;
            }
            if (humidity - finishedHumidity < LaundryRules.HUMIDITY_RISE_PP) {
                return;
            }
            baseline = finishedHumidity;
            finishedKnown = false;
        }
        service.ask(LaundryTrigger.HUMIDITY_RISE, baseline);
    }
}
