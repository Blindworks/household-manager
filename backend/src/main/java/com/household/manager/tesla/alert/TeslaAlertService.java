package com.household.manager.tesla.alert;

import com.household.manager.common.DeliveryResult;
import com.household.manager.entitystate.EntityStateService;
import com.household.manager.model.entity.EntityState;
import com.household.manager.rainradar.RainRadarPollingService;
import com.household.manager.tesla.TeslaRawStateStore;
import com.household.manager.tesla.TeslaVehicleRefreshedEvent;
import com.household.manager.tesla.TeslaVehicleService;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * Runs the Tesla alerts after every successful read of the car (no extra polling, no extra
 * Tesla API calls) and once a day for date-based maintenance. Evaluation and delivery run on
 * an own single thread, so a slow push service never holds up the vehicle refresh. Never throws.
 */
@Service
@Slf4j
public class TeslaAlertService {

    private final TeslaAlertSettingsService settingsService;
    private final TeslaAlertNotifier notifier;
    private final TeslaRawStateStore rawStateStore;
    private final EntityStateService entityStateService;
    private final TeslaVehicleService vehicleService;
    private final Clock clock;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "tesla-alerts");
        thread.setDaemon(true);
        return thread;
    });

    public TeslaAlertService(TeslaAlertSettingsService settingsService, TeslaAlertNotifier notifier,
                             TeslaRawStateStore rawStateStore, EntityStateService entityStateService,
                             TeslaVehicleService vehicleService, Clock clock) {
        this.settingsService = settingsService;
        this.notifier = notifier;
        this.rawStateStore = rawStateStore;
        this.entityStateService = entityStateService;
        this.vehicleService = vehicleService;
        this.clock = clock;
    }

    @EventListener
    public void onRefreshed(TeslaVehicleRefreshedEvent event) {
        try {
            executor.execute(() -> evaluate(event));
        } catch (RejectedExecutionException ex) {
            log.warn("Tesla alerts skipped: {}", ex.getMessage());
        }
    }

    /** Daily check of date-based maintenance (the car may sleep for days without a fresh read). */
    @Scheduled(cron = "0 5 9 * * *", zone = "Europe/Berlin")
    public void dailyMaintenance() {
        try {
            executor.execute(this::evaluateMaintenance);
        } catch (RejectedExecutionException ex) {
            log.warn("Tesla maintenance check skipped: {}", ex.getMessage());
        }
    }

    /** Sends a test message through the switched-on channels (admin page button). */
    public DeliveryResult sendTest() {
        TeslaAlertSettings settings = settingsService.current();
        if (!settings.pushEnabled() && !settings.telegramEnabled()) {
            return DeliveryResult.failed("Push und Telegram sind ausgeschaltet.");
        }
        return notifier.deliver(settings, null, null, new TeslaAlert(null, "Testnachricht der Tesla-Warnungen."));
    }

    /** Last odometer reading seen by the alerts, for "done today" on the admin page. */
    public Double lastOdometerKm() {
        return settingsService.memory().getLastOdometerKm();
    }

    void evaluate(TeslaVehicleRefreshedEvent event) {
        try {
            TeslaAlertSettings settings = settingsService.current();
            TeslaAlertMemory memory = settingsService.memory();
            TeslaAlertInputs inputs = TeslaAlertInputsParser.parse(event.vehicle(),
                    rawStateStore.latest(event.vehicle().vin()), event.atHome(), raining());
            List<TeslaAlert> alerts = TeslaAlertEvaluator.evaluate(settings, inputs, memory, clock.instant(),
                    clock.getZone());
            settingsService.saveMemory(memory);
            alerts.forEach(alert -> deliver(settings, inputs.vin(), inputs.name(), alert));
        } catch (Exception ex) {
            log.warn("Tesla alerts failed: {}", ex.getMessage(), ex);
        }
    }

    void evaluateMaintenance() {
        try {
            TeslaAlertSettings settings = settingsService.current();
            TeslaAlertMemory memory = settingsService.memory();
            List<TeslaAlert> alerts = TeslaAlertEvaluator.maintenance(settings, memory, LocalDate.now(clock));
            if (alerts.isEmpty()) {
                return;
            }
            settingsService.saveMemory(memory);
            String vin = vin();
            alerts.forEach(alert -> deliver(settings, vin, memory.getLastName(), alert));
        } catch (Exception ex) {
            log.warn("Tesla maintenance check failed: {}", ex.getMessage(), ex);
        }
    }

    private void deliver(TeslaAlertSettings settings, String vin, String name, TeslaAlert alert) {
        log.info("Tesla alert {}: {}", alert.type(), alert.message());
        DeliveryResult result = notifier.deliver(settings, vin, name, alert);
        if (!result.delivered()) {
            log.warn("Tesla alert {} not delivered: {}", alert.type(), result.failure());
        }
    }

    private String vin() {
        try {
            var vehicle = vehicleService.currentVehicle();
            return vehicle == null ? null : vehicle.vin();
        } catch (Exception ex) {
            return null;
        }
    }

    /** Rain radar at the house; {@code null} when unknown or unavailable. */
    private Boolean raining() {
        try {
            return entityStateService.getByEntityId(RainRadarPollingService.RAINING_ENTITY_ID)
                    .map(EntityState::getState)
                    .map(state -> "on".equals(state) ? Boolean.TRUE : "off".equals(state) ? Boolean.FALSE : null)
                    .orElse(null);
        } catch (Exception ex) {
            return null;
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}
