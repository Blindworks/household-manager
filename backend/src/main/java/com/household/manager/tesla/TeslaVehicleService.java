package com.household.manager.tesla;

import com.household.manager.audit.AuditService;
import com.household.manager.entitystate.EntityStateService;
import com.household.manager.entitystate.EntityStateUpdate;
import com.household.manager.tesla.climate.TeslaClimateCommand;
import com.household.manager.tesla.commandlog.TeslaCommandLogInfo;
import com.household.manager.tesla.commandlog.TeslaCommandLogService;
import com.household.manager.tesla.dto.TeslaStatusResponse;
import com.household.manager.tesla.fleet.FleetVehicleSource;
import com.household.manager.tesla.dto.TeslaVehicleView;
import com.household.manager.tesla.place.TeslaPlaceService;
import com.household.manager.tesla.tires.TeslaTirePressureService;
import com.household.manager.tractive.GeoZone;
import com.household.manager.tractive.TractiveHomeSettings;
import com.household.manager.tractive.TractiveHomeSettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Einzige Stelle mit dem Fahrzeugstand: holt ihn bei der eingestellten Quelle (Tessie oder Fleet API,
 * dort zusätzlich live über Fleet Telemetry), hält den letzten Erfolg im
 * Speicher (nach einem Neustart leer bis zum ersten Abruf; schläft das Auto dann, gilt der zuletzt
 * gespeicherte Stand aus {@link TeslaLastStateStore}), meldet die Entitäten und führt
 * Befehle aus. Ein gescheiterter Abruf lässt den letzten Stand stehen, die Entitäten werden
 * {@code unavailable} mit erhaltenen Attributen.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TeslaVehicleService {

    /**
     * „Zuhause“ = höchstens so weit vom Hundetracker-Zuhause (Admin → Hundetracker-Zuhause)
     * entfernt; mindestens 150 m, weil das Auto nicht im Hausmittelpunkt parkt.
     */
    static final double MIN_HOME_RADIUS_METERS = 150;

    private final TeslaProperties properties;
    private final TeslaSettingsService settingsService;
    private final List<TeslaVehicleSource> sources;
    private final TeslaEntityMapper entityMapper;
    private final EntityStateService entityStateService;
    private final TractiveHomeSettingsService homeSettingsService;
    private final AuditService auditService;
    private final TeslaTirePressureService tirePressureService;
    private final TeslaPlaceService placeService;
    private final Clock clock;
    private final ApplicationEventPublisher eventPublisher;
    private final TeslaCommandLogService commandLog;
    private final TeslaLastStateStore lastStateStore;

    private TeslaVehicleSnapshot vehicle;
    private Boolean atHome;
    private final TeslaParkingTracker parking = new TeslaParkingTracker();
    private Instant polledAt;
    private Instant lastAttemptAt;
    private String lastError;
    /** The last read found the car asleep (offers the wake-up button). */
    private boolean asleep;
    /** The one automatic wake per process (car asleep, nothing stored) was already tried. */
    private boolean bootstrapAttempted;
    /** VIN, die ohne Auswahl im Admin automatisch genommen wurde (erstes Fahrzeug des Kontos). */
    private String resolvedVin;
    /** First car of the Fleet account, for Fleet-only reads while Tessie is the active source. */
    private String fleetVin;
    private List<EntityStateUpdate> lastUpdates = List.of();
    /** Last Fleet Telemetry message; while it streams, full reads are only a rare safety net. */
    private Instant lastTelemetryAt;

    /** With live telemetry the Fleet API is read only this often (each read is billed). */
    static final Duration TELEMETRY_SAFETY_INTERVAL = Duration.ofHours(6);
    /** Telemetry counts as live when a message came within this window (the car sleeps at night). */
    static final Duration TELEMETRY_LIVE_WINDOW = Duration.ofHours(24);
    /** Lower bound for Fleet API polling without telemetry; keeps the bill below Tesla's monthly credit. */
    static final Duration FLEET_MIN_POLL_INTERVAL = Duration.ofMinutes(15);
    /** Commands that open or close parts of the car; refused while the last known state is driving. */
    static final java.util.Set<TeslaCommand> OPENING_COMMANDS = java.util.EnumSet.of(
            TeslaCommand.OPEN_FRUNK, TeslaCommand.TOGGLE_TRUNK, TeslaCommand.VENT_WINDOWS,
            TeslaCommand.CLOSE_WINDOWS);

    public boolean isConfigured() {
        return properties.isEnabled() && source().isConfigured();
    }

    /**
     * Whether the car is at home according to a read no older than {@code maxAge}. Null when the
     * last read is older, the car was found asleep or the position is unknown.
     */
    public synchronized Boolean freshAtHome(Duration maxAge) {
        if (polledAt == null || asleep || polledAt.isBefore(clock.instant().minus(maxAge))) {
            return null;
        }
        return atHome;
    }

    /** The source chosen on the admin page (Tessie or the Fleet API). */
    TeslaVehicleSource source() {
        TeslaSource wanted = settingsService.current().source();
        return sources.stream().filter(s -> s.kind() == wanted).findFirst()
                .orElseThrow(() -> new IllegalStateException("Tesla source " + wanted + " not available"));
    }

    /** True, wenn seit dem letzten Versuch das eingestellte Intervall vergangen ist. */
    public synchronized boolean isDue() {
        if (lastAttemptAt == null) {
            return true;
        }
        Duration interval = effectiveInterval();
        // 5 s Spielraum, damit ein 60-s-Takt ein 1-Minuten-Intervall nicht jedes zweite Mal verpasst
        return !clock.instant().isBefore(lastAttemptAt.plus(interval).minusSeconds(5));
    }

    /**
     * Interval between two regular reads with the current settings (source, telemetry), without
     * the faster driving/charging intervals; the state history derives its gap limit from it.
     */
    public synchronized Duration pollInterval() {
        return regularInterval();
    }

    /** Interval until the next read right now: shorter while the last read showed the car driving or charging. */
    public synchronized Duration currentPollInterval() {
        return effectiveInterval();
    }

    private Duration effectiveInterval() {
        Duration regular = regularInterval();
        if (telemetryLive() || asleep || lastError != null) {
            return regular;
        }
        return settingsService.activePolling().intervalFor(currentVehicle(), regular);
    }

    private Duration regularInterval() {
        TeslaSettings settings = settingsService.current();
        if (settings.source() != TeslaSource.FLEET) {
            return Duration.ofMinutes(settings.pollIntervalMinutes());
        }
        return telemetryLive() ? TELEMETRY_SAFETY_INTERVAL : fleetPollInterval();
    }

    private boolean telemetryLive() {
        return settingsService.current().source() == TeslaSource.FLEET && lastTelemetryAt != null
                && clock.instant().isBefore(lastTelemetryAt.plus(TELEMETRY_LIVE_WINDOW));
    }

    /** Interval of the regular Fleet API reads without live telemetry (at least {@link #FLEET_MIN_POLL_INTERVAL}). */
    public Duration fleetPollInterval() {
        Duration configured = Duration.ofMinutes(settingsService.current().pollIntervalMinutes());
        return configured.compareTo(FLEET_MIN_POLL_INTERVAL) < 0 ? FLEET_MIN_POLL_INTERVAL : configured;
    }

    /**
     * Holt den Stand bei der eingestellten Quelle und meldet die Entitäten. Schläft das Auto
     * (nur Fleet API), bleibt der letzte Stand gültig und nichts wird {@code unavailable}.
     *
     * @throws TeslaException        wenn Tessie nicht antwortet
     * @throws IllegalStateException wenn nichts konfiguriert ist
     */
    public synchronized void refresh() {
        TeslaSettings settings = settingsService.current();
        TeslaVehicleSource source = source();
        if (!properties.isEnabled() || !source.isConfigured()) {
            throw new IllegalStateException("Tesla ist nicht eingerichtet (Admin → Tesla).");
        }
        lastAttemptAt = clock.instant();
        String vin = null;
        try {
            vin = vinFor(settings, source);
            TeslaVehicleSnapshot snapshot = source.fetchState(vin);
            Boolean home = atHome(snapshot);
            vehicle = snapshot;
            atHome = home;
            polledAt = clock.instant();
            parking.update(snapshot, polledAt);
            lastError = null;
            asleep = false;
            lastStateStore.save(snapshot, polledAt, home);
            reportEntities(snapshot, home);
            publishRefreshed(snapshot, home);
            tirePressureService.record(snapshot.vin(), snapshot.tirePressure());
        } catch (TeslaVehicleAsleepException ex) {
            onAsleep(vin);
        } catch (RuntimeException ex) {
            lastError = ex.getMessage();
            asleep = false;
            markUnavailable();
            throw ex;
        }
    }

    public synchronized TeslaStatusResponse status() {
        TeslaSettings settings = settingsService.current();
        boolean configured = properties.isEnabled() && source().isConfigured();
        if (!configured) {
            return new TeslaStatusResponse(false, null, null, null);
        }
        boolean sameVehicle = vehicle != null
                && (settings.vin() == null || settings.vin().equalsIgnoreCase(vehicle.vin()));
        return new TeslaStatusResponse(true,
                sameVehicle ? toView(vehicle, atHome) : null,
                sameVehicle ? local(polledAt) : null,
                lastError, null, null, asleep ? Boolean.TRUE : null);
    }

    /**
     * Führt einen Befehl aus und lädt danach den Stand neu. Scheitert nur das Nachladen,
     * gilt der Befehl trotzdem als ausgeführt.
     */
    public TeslaStatusResponse execute(TeslaCommand command) {
        return execute(command, null);
    }

    /**
     * Like {@link #execute(TeslaCommand)} for commands with a value (charge limit, amps, schedule).
     * The value is checked against the command's range and the car's last known bounds.
     */
    public TeslaStatusResponse execute(TeslaCommand command, Integer value) {
        return run("tesla.command", OPENING_COMMANDS.contains(command), command.name().toLowerCase(java.util.Locale.ROOT)
                        + (value == null ? "" : "=" + value),
                TeslaCommandLogInfo.of(command, value),
                known -> command.validate(value, known == null ? null : known.charge()),
                (source, vin) -> source.sendCommand(vin, command, value));
    }

    /**
     * Changes one climate setting (target temperature, seat or steering wheel heater, keeper mode,
     * overheat protection …) and reloads the state like {@link #execute}.
     *
     * @throws IllegalArgumentException when the command is incomplete or out of range
     */
    public TeslaStatusResponse executeClimate(TeslaClimateCommand command) {
        TeslaClimateCommand validated = command.validate();
        return run("tesla.climate", false, validated.auditDetail(),
                TeslaCommandLogInfo.of(validated), known -> { },
                (source, vin) -> source.sendClimateCommand(vin, validated));
    }

    /** Sends a navigation destination (address or saved place) to the car and reloads the state like {@link #execute}. */
    public TeslaStatusResponse navigate(TeslaDestination destination) {
        return run("tesla.navigation", false, destination.auditDetail(),
                TeslaCommandLogInfo.of(destination), known -> { },
                (source, vin) -> source.sendDestination(vin, destination));
    }

    /**
     * Wakes the sleeping car on a user action (Tessie or Fleet {@code wake_up}) and reads the state
     * right after, like {@link #execute}. With the Fleet API this is the most expensive call.
     */
    public TeslaStatusResponse wakeUp() {
        return run("tesla.wake", false, "wake_up", TeslaCommandLogInfo.wakeUp(), known -> { },
                TeslaVehicleSource::wakeUp);
    }

    /**
     * Fills an empty tile once: when the car is asleep and no read of it is known (nothing stored for
     * this VIN, e.g. right after the deploy of the last-state store), wakes it a single time per process
     * so one full read can be stored. Every later restart restores that stored state without waking.
     * Never throws.
     */
    public void bootstrapLastStateIfMissing() {
        synchronized (this) {
            if (bootstrapAttempted || !asleep || vehicle != null || !isConfigured()) {
                return;
            }
            bootstrapAttempted = true;
        }
        try {
            log.info("Tesla schläft und kein Stand bekannt: einmaliges Aufwecken für den ersten Stand");
            wakeUp();
        } catch (RuntimeException ex) {
            log.warn("Einmaliges Aufwecken des Tesla fehlgeschlagen: {}", ex.getMessage());
        }
    }

    /**
     * Shared command path: checks the setup (and refuses opening commands while driving), validates against the last known state, sends,
     * logs the attempt in the command log (success or error), audits after success and reloads. A failed reload does not fail the command.
     */
    private TeslaStatusResponse run(String auditAction, boolean refusedWhileDriving, String detail,
                                    TeslaCommandLogInfo logInfo,
                                    java.util.function.Consumer<TeslaVehicleSnapshot> validator,
                                    java.util.function.BiConsumer<TeslaVehicleSource, String> sender) {
        TeslaSettings settings = settingsService.current();
        TeslaVehicleSource source = source();
        if (!properties.isEnabled() || !source.isConfigured()) {
            throw new IllegalStateException("Tesla ist nicht eingerichtet (Admin → Tesla).");
        }
        String vin;
        TeslaVehicleSnapshot known;
        synchronized (this) {
            vin = vinFor(settings, source);
            known = vehicle != null && vin.equalsIgnoreCase(vehicle.vin()) ? vehicle : null;
            if (refusedWhileDriving && vehicle != null && vehicle.isDriving()) {
                throw new IllegalStateException("Während der Fahrt geht das nicht.");
            }
        }
        validator.accept(known);
        log.info("Tesla-Befehl {} für {} über {}", detail, vin, source.kind());
        Instant sentAt = clock.instant();
        try {
            sender.accept(source, vin);
        } catch (RuntimeException ex) {
            commandLog.record(logInfo, vin, source.kind(), sentAt, errorText(ex));
            throw ex;
        }
        commandLog.record(logInfo, vin, source.kind(), sentAt, null);
        auditService.record(auditAction, detail + " " + vin + " via " + source.kind());
        try {
            refresh();
        } catch (RuntimeException ex) {
            log.warn("Tesla-Stand nach Befehl {} nicht nachgeladen: {}", detail, ex.getMessage());
        }
        return status();
    }

    private static String errorText(RuntimeException ex) {
        return ex.getMessage() != null && !ex.getMessage().isBlank() ? ex.getMessage() : ex.getClass().getSimpleName();
    }

    /**
     * Reads something from the car on a user action (not a command: no audit, no reload) always
     * through the Fleet API, whatever source is chosen for polling and commands. Uses the chosen
     * VIN, else the first car of the Fleet account.
     *
     * @throws IllegalStateException when the Fleet API is not connected (400)
     */
    public <T> T readFromFleet(java.util.function.BiFunction<FleetVehicleSource, String, T> reader) {
        FleetVehicleSource fleet = sources.stream()
                .filter(FleetVehicleSource.class::isInstance).map(FleetVehicleSource.class::cast)
                .findFirst().orElse(null);
        if (!properties.isEnabled() || fleet == null || !fleet.isConfigured()) {
            throw new IllegalStateException(
                    "Dafür muss „Tesla direkt“ verbunden sein (Admin → Tesla, „Mit Tesla verbinden“).");
        }
        TeslaSettings settings = settingsService.current();
        String vin;
        synchronized (this) {
            if (settings.vin() != null) {
                vin = settings.vin();
            } else if (settings.source() == TeslaSource.FLEET) {
                vin = vinFor(settings, fleet);
            } else {
                if (fleetVin == null) {
                    List<TeslaVehicleSummary> vehicles = fleet.listVehicles();
                    if (vehicles.isEmpty()) {
                        throw new TeslaException("Im verbundenen Tesla-Konto ist kein Fahrzeug.");
                    }
                    fleetVin = vehicles.get(0).vin();
                }
                vin = fleetVin;
            }
        }
        return reader.apply(fleet, vin);
    }

    /**
     * Fahrzeugliste des Kontos für die Admin-Seite. Bei Tessie lässt sich ein neuer, noch nicht
     * gespeicherter Token prüfen; bei der Fleet API gilt immer das verbundene Konto.
     */
    public List<TeslaVehicleSummary> listVehicles(String token) {
        TeslaVehicleSource source = source();
        if (source instanceof TessieVehicleSource tessie) {
            String effective = token != null && !token.isBlank()
                    ? token.trim() : settingsService.current().apiToken();
            if (effective == null || effective.isBlank()) {
                throw new IllegalStateException("Bitte zuerst einen Tessie-Token eintragen.");
            }
            return tessie.listVehicles(effective);
        }
        if (!source.isConfigured()) {
            throw new IllegalStateException("Bitte zuerst mit Tesla verbinden.");
        }
        return source.listVehicles();
    }

    /** VIN of the chosen car (from the settings or the first car of the account). */
    public synchronized String targetVin() {
        return vinFor(settingsService.current(), source());
    }

    private String vinFor(TeslaSettings settings, TeslaVehicleSource source) {
        if (settings.vin() != null) {
            return settings.vin();
        }
        if (resolvedVin == null) {
            List<TeslaVehicleSummary> vehicles = source.listVehicles();
            if (vehicles.isEmpty()) {
                throw new TeslaException("Im verbundenen Konto ist kein Fahrzeug.");
            }
            resolvedVin = vehicles.get(0).vin();
        }
        return resolvedVin;
    }

    private Boolean atHome(TeslaVehicleSnapshot snapshot) {
        if (snapshot.latitude() == null || snapshot.longitude() == null) {
            return null;
        }
        TractiveHomeSettings home;
        try {
            home = homeSettingsService.getSettings();
        } catch (Exception ex) {
            log.warn("Zuhause für Tesla nicht lesbar: {}", ex.getMessage());
            return null;
        }
        if (home.homeLatitude() == null || home.homeLongitude() == null) {
            return null;
        }
        double distance = GeoZone.distanceMeters(snapshot.latitude(), snapshot.longitude(),
                home.homeLatitude(), home.homeLongitude());
        return distance <= Math.max(MIN_HOME_RADIUS_METERS, home.homeRadiusMeters());
    }

    private void reportEntities(TeslaVehicleSnapshot snapshot, Boolean home) {
        try {
            List<EntityStateUpdate> updates = new java.util.ArrayList<>(entityMapper.map(snapshot, home, placeState(snapshot)));
            updates.addAll(tirePressureService.entities(snapshot));
            updates.forEach(entityStateService::reportState);
            lastUpdates = List.copyOf(updates);
        } catch (Exception ex) {
            log.warn("Tesla-Entitäten nicht gemeldet: {}", ex.getMessage());
        }
    }

    /** State of the place entity: place name, {@code away} outside all places, {@code null} without position. */
    private String placeState(TeslaVehicleSnapshot snapshot) {
        if (snapshot.latitude() == null || snapshot.longitude() == null) {
            return null;
        }
        String name = placeService.matcher().nameAt(snapshot.latitude(), snapshot.longitude());
        return name != null ? name : TeslaEntityMapper.AWAY;
    }

    private void publishRefreshed(TeslaVehicleSnapshot snapshot, Boolean home) {
        try {
            eventPublisher.publishEvent(new TeslaVehicleRefreshedEvent(snapshot, home));
        } catch (Exception ex) {
            log.warn("Tesla refresh listener failed: {}", ex.getMessage());
        }
    }

    private void publishAsleep(String vin) {
        if (vin == null) {
            return;
        }
        try {
            eventPublisher.publishEvent(new TeslaVehicleAsleepEvent(vin, clock.instant()));
        } catch (Exception ex) {
            log.warn("Tesla asleep listener failed: {}", ex.getMessage());
        }
    }

    private void markUnavailable() {
        for (EntityStateUpdate update : lastUpdates) {
            if ("unavailable".equals(update.state())) {
                continue;
            }
            try {
                entityStateService.reportState(EntityStateUpdate.builder()
                        .entityId(update.entityId())
                        .domain(update.domain())
                        .source(update.source())
                        .sourceRef(update.sourceRef())
                        .friendlyName(update.friendlyName())
                        .state("unavailable")
                        .attributes(update.attributes())
                        .build());
            } catch (Exception ex) {
                log.warn("Tesla-Entität {} nicht als unavailable gemeldet: {}", update.entityId(), ex.getMessage());
            }
        }
        lastUpdates = lastUpdates.stream()
                .map(u -> EntityStateUpdate.builder().entityId(u.entityId()).domain(u.domain())
                        .source(u.source()).sourceRef(u.sourceRef()).friendlyName(u.friendlyName())
                        .state("unavailable").attributes(u.attributes()).build())
                .toList();
    }

    private TeslaVehicleView toView(TeslaVehicleSnapshot v, Boolean home) {
        return new TeslaVehicleView(v.vin(), v.displayName(), v.vehicleState(), v.batteryLevel(), v.rangeKm(),
                v.chargeLimit(), v.chargingState(), v.chargingState() == null ? null : v.isCharging(),
                v.pluggedIn(), v.chargerPowerKw(), v.minutesToFullCharge(), v.scheduledChargingPending(),
                local(v.scheduledChargeAt()), v.chargePortOpen(), v.locked(), v.sentryMode(), v.climateOn(), v.defrostOn(),
                v.insideTemp(), v.outsideTemp(), home, v.shiftState(), v.carType(), v.exteriorColor(),
                local(v.measuredAt()), v.charge(), v.latitude(), v.longitude(), v.heading(), local(v.positionAt()),
                local(parking.parkedSince()), parking.isMinimum() ? Boolean.TRUE : null, v.openings(), v.climate(),
                placeService.matcher().nameAt(v.latitude(), v.longitude()));
    }

    private LocalDateTime local(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, clock.getZone());
    }

    /** Letzter Stand des eingestellten Fahrzeugs, {@code null} bis zum ersten Abruf. */
    public synchronized TeslaVehicleSnapshot currentVehicle() {
        TeslaSettings settings = settingsService.current();
        if (vehicle == null || (settings.vin() != null && !settings.vin().equalsIgnoreCase(vehicle.vin()))) {
            return null;
        }
        return vehicle;
    }

    /**
     * Applies Fleet Telemetry signals of one car (merged by {@code TeslaTelemetryListener}).
     * Ignored unless the Fleet API is the chosen source and the VIN is the chosen car.
     */
    public synchronized void applyTelemetry(String vin, java.util.function.UnaryOperator<TeslaVehicleSnapshot> update) {
        TeslaSettings settings = settingsService.current();
        if (!properties.isEnabled() || settings.source() != TeslaSource.FLEET || vin == null) {
            return;
        }
        String wanted = settings.vin() != null ? settings.vin() : resolvedVin;
        if (wanted == null && vehicle != null) {
            wanted = vehicle.vin();
        }
        if (wanted != null && !wanted.equalsIgnoreCase(vin)) {
            return;
        }
        if (wanted == null) {
            resolvedVin = vin;
        }
        TeslaVehicleSnapshot base = vehicle != null && vehicle.vin().equalsIgnoreCase(vin)
                ? vehicle : TeslaVehicleSnapshot.builder().vin(vin).build();
        TeslaVehicleSnapshot merged = update.apply(base);
        Boolean home = atHome(merged);
        vehicle = merged;
        atHome = home;
        polledAt = clock.instant();
        parking.update(merged, polledAt);
        lastTelemetryAt = clock.instant();
        lastError = null;
        asleep = false;
        reportEntities(merged, home);
    }

    /** Time of the last Fleet Telemetry message, {@code null} if none since startup. */
    public synchronized Instant lastTelemetryAt() {
        return lastTelemetryAt;
    }

    /** Sleeping car: keep the last state, show it as asleep, no error and no {@code unavailable}. */
    private void onAsleep(String vin) {
        asleep = true;
        publishAsleep(vin);
        if (vehicle == null) {
            restoreLastState(vin);
        }
        if (vehicle == null) {
            lastError = "Das Auto schläft – Daten kommen, sobald es aufwacht.";
            return;
        }
        lastError = null;
        if (!"asleep".equals(vehicle.vehicleState())) {
            vehicle = vehicle.toBuilder().vehicleState("asleep").build();
            reportEntities(vehicle, atHome);
        }
    }

    /**
     * After a restart the sleeping car sends nothing; the last stored read keeps the tile with its
     * buttons (a command wakes the car itself). Only the same car counts.
     */
    private void restoreLastState(String vin) {
        lastStateStore.load()
                .filter(stored -> vin != null && vin.equalsIgnoreCase(stored.vehicle().vin()))
                .ifPresent(stored -> {
                    vehicle = stored.vehicle();
                    atHome = stored.atHome();
                    polledAt = stored.polledAt();
                    log.info("Tesla schläft: letzter gespeicherter Stand von {} übernommen", polledAt);
                });
    }

    /** Wird beim Speichern der Einstellungen gerufen: neuer Token, andere Quelle oder anderes Fahrzeug. */
    public synchronized void onSettingsChanged() {
        resolvedVin = null;
        fleetVin = null;
        lastAttemptAt = null;
        asleep = false;
        bootstrapAttempted = false;
        if (!Objects.equals(settingsService.current().vin(), vehicle == null ? null : vehicle.vin())) {
            lastError = null;
        }
    }
}
