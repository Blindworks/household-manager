package com.household.manager.charging;

import com.household.manager.charging.forecast.ChargingForecast;
import com.household.manager.charging.forecast.ChargingForecastService;
import com.household.manager.charging.forecast.ChargingHistoryRecorder;
import com.household.manager.entitystate.EntityDomain;
import com.household.manager.entitystate.EntitySource;
import com.household.manager.entitystate.EntityStateService;
import com.household.manager.entitystate.EntityStateUpdate;
import com.household.manager.entitystate.mapper.ChargingEntityMapper;
import com.household.manager.model.entity.ChargingFavorite;
import com.household.manager.model.entity.ChargingPointOccupancy;
import com.household.manager.systemlog.SystemJobMonitor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Zwei getrennte Poll-Pfade (Umkreis alle 5 min, Favoriten jede Minute), beide werfen nie.
 * Ein Fehler bei einem Favoriten stoert die anderen nicht; bei einem Rate-Limit bricht der
 * Durchlauf sofort ab (jeder weitere Abruf wuerde es hochschaukeln).
 */
@Service
@Slf4j
public class ChargingPollingService {

    private static final Duration MIN_FORCED_REFRESH_GAP = Duration.ofSeconds(15);

    private final ChargingProperties properties;
    private final ChargingStationSource source;
    private final ChargingSettingsService settingsService;
    private final ChargingFavoriteService favoriteService;
    private final ChargingOccupancyTracker tracker;
    private final ChargingSnapshot snapshot;
    private final ChargingEntityMapper mapper;
    private final EntityStateService entityStateService;
    private final Clock clock;
    private final SystemJobMonitor jobMonitor;
    private final ChargingHistoryRecorder historyRecorder;
    private final ChargingForecastService forecastService;
    private final ChargingStationMigrator stationMigrator;
    private final ChargingWatchService watchService;

    /** Zuletzt erfolgreich gemeldete Updates je Station; Basis fuer unavailable mit erhaltenen Attributen. */
    private final Map<String, EntityStateUpdate> lastReported = new HashMap<>();

    /**
     * Letzte Beobachtung je Station (nur im Speicher). Die Gutschrift ist der tatsaechliche Abstand,
     * hoechstens das Poll-Intervall - sonst blaehte ein manueller Refresh die Beobachtungszeit auf.
     */
    private final Map<String, Instant> lastObservedAt = new HashMap<>();
    private volatile Instant lastForcedRefreshAt;

    public ChargingPollingService(ChargingProperties properties, ChargingStationSource source,
                                  ChargingSettingsService settingsService, ChargingFavoriteService favoriteService,
                                  ChargingOccupancyTracker tracker, ChargingSnapshot snapshot,
                                  ChargingEntityMapper mapper, EntityStateService entityStateService, Clock clock,
                                  SystemJobMonitor jobMonitor, ChargingHistoryRecorder historyRecorder,
                                  ChargingForecastService forecastService,
                                  ChargingStationMigrator stationMigrator,
                                  ChargingWatchService watchService) {
        this.properties = properties;
        this.source = source;
        this.settingsService = settingsService;
        this.favoriteService = favoriteService;
        this.tracker = tracker;
        this.snapshot = snapshot;
        this.mapper = mapper;
        this.entityStateService = entityStateService;
        this.clock = clock;
        this.jobMonitor = jobMonitor;
        this.historyRecorder = historyRecorder;
        this.forecastService = forecastService;
        this.stationMigrator = stationMigrator;
        this.watchService = watchService;
    }

    @Scheduled(fixedDelayString = "#{${charging.area-poll-seconds:300} * 1000}",
            initialDelayString = "${charging.initial-delay-ms:25000}")
    public void scheduledArea() {
        if (isInactive()) {
            return;
        }
        try {
            pollArea();
        } catch (Exception ex) {
            log.warn("Ladesaeulen-Umkreis-Poll fehlgeschlagen: {}", ex.getMessage());
            jobMonitor.reportFailure(ex.getMessage());
        }
    }

    @Scheduled(fixedDelayString = "#{${charging.favorite-poll-seconds:60} * 1000}",
            initialDelayString = "${charging.initial-delay-ms:25000}")
    public void scheduledFavorites() {
        if (isInactive()) {
            return;
        }
        try {
            pollFavorites();
        } catch (Exception ex) {
            log.warn("Ladesaeulen-Favoriten-Poll fehlgeschlagen: {}", ex.getMessage());
            jobMonitor.reportFailure(ex.getMessage());
        }
    }

    /** Meldet „nicht aktiv“ an den Job-Monitor, wenn die Anbindung aus oder ohne Key ist. */
    private boolean isInactive() {
        if (!properties.isEnabled()) {
            jobMonitor.reportInactive("Ladesäulen-Anbindung deaktiviert");
            return true;
        }
        String apiKey = properties.getEnbw().getApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            jobMonitor.reportInactive("kein EnBW-API-Key gesetzt");
            return true;
        }
        return false;
    }

    /** Ein Umkreis-Abruf; wirft bei Quellenfehler (der Scheduler faengt, refreshNow reicht durch). */
    public void pollArea() {
        ChargingSettings settings = settingsService.getSettings();
        if (!settings.isConfigured()) {
            log.debug("Ladesaeulen: kein Zuhause konfiguriert, kein Umkreis-Poll");
            jobMonitor.reportInactive("kein Zuhause konfiguriert");
            return;
        }
        BoundingBox box = BoundingBox.around(settings.homeLatitude(), settings.homeLongitude(), settings.radiusKm());
        List<ChargingStation> raw = source.searchArea(box, settings.minPowerKw());
        List<ChargingStation> filtered = ChargingAreaFilter.filter(raw, settings.homeLatitude(),
                settings.homeLongitude(), settings.radiusKm(), settings.minPowerKw());
        snapshot.updateArea(filtered, clock.instant());
        try {
            favoriteService.fillMissingAddresses(filtered);
        } catch (RuntimeException e) {
            log.warn("Adressen der Ladesaeulen-Favoriten nicht gespeichert: {}", e.getMessage());
        }
        log.debug("Ladesaeulen-Umkreis: {} von {} Stationen im Kreis", filtered.size(), raw.size());
        watchService.checkWatches();
    }

    /** Ein Favoriten-Durchlauf; Fehler je Favorit isoliert, Rate-Limit bricht ab. */
    public synchronized void pollFavorites() {
        List<ChargingFavorite> favorites = favoriteService.list();
        Map<String, ChargingStationDetails> details = new LinkedHashMap<>();
        Map<String, ChargingFavorite> current = new LinkedHashMap<>();
        favorites.forEach(f -> current.put(f.getStationId(), f));

        // Entfernte Favoriten: einmal unavailable, dann vergessen (sonst blieben sie ewig auf dem letzten Wert).
        for (String stationId : List.copyOf(lastReported.keySet())) {
            if (!current.containsKey(stationId)) {
                reportUnavailable(stationId);
                lastReported.remove(stationId);
            }
        }

        boolean rateLimited = false;
        for (ChargingFavorite favorite : favorites) {
            String stationId = favorite.getStationId();
            try {
                ChargingStationDetails stationDetails = source.stationDetails(stationId);
                stationMigrator.stationFound(stationId);
                tracker.record(stationDetails);
                recordObservation(stationId, stationDetails);
                details.put(stationId, stationDetails);
                Map<String, ChargingPointOccupancy> occupancy = tracker.occupancyFor(stationId);
                Optional<ChargingForecast> forecast = forecastFor(stationId, stationDetails, occupancy);
                EntityStateUpdate update = mapper.map(favorite, stationDetails, occupancy, forecast);
                entityStateService.reportState(update);
                lastReported.put(stationId, update);
            } catch (ChargingRateLimitException ex) {
                log.warn("Ladesaeulen-Favoriten: Rate-Limit bei {}, Durchlauf abgebrochen", stationId);
                reportUnavailable(favorite);
                rateLimited = true;
                break;
            } catch (ChargingStationNotFoundException ex) {
                log.warn("Ladesaeulen-Favorit {} nicht lesbar: {}", stationId, ex.getMessage());
                reportUnavailable(favorite);
                // Umgezogen: die alte Entitaet meldet der naechste Lauf einmal unavailable (Favorit fehlt dann),
                // die neue Id wird ab dem naechsten Lauf abgefragt
                stationMigrator.stationNotFound(favorite, current.keySet())
                        .ifPresent(newId -> lastObservedAt.remove(stationId));
            } catch (Exception ex) {
                log.warn("Ladesaeulen-Favorit {} nicht lesbar: {}", stationId, ex.getMessage());
                reportUnavailable(favorite);
            }
        }
        if (rateLimited) {
            jobMonitor.reportFailure("Rate-Limit der Ladesäulen-Quelle");
        } else if (!favorites.isEmpty() && details.isEmpty()) {
            jobMonitor.reportFailure("kein Favorit lesbar");
        }
        // Erfolgreich gelesene Details ersetzen den Stand; fehlgeschlagene behalten den alten Snapshot-Eintrag.
        Map<String, ChargingStationDetails> merged = new LinkedHashMap<>();
        for (String stationId : current.keySet()) {
            ChargingStationDetails fresh = details.get(stationId);
            if (fresh != null) {
                merged.put(stationId, fresh);
            } else {
                snapshot.details(stationId).ifPresent(old -> merged.put(stationId, old));
            }
        }
        Instant polledAt = (!details.isEmpty() || favorites.isEmpty()) ? clock.instant() : snapshot.lastPolledAt();
        snapshot.updateFavoriteDetails(merged, polledAt);
        watchService.checkWatches();
    }

    /** Die Vorhersage ist Beiwerk: ein Fehler darf die Entität nie verhindern. */
    private Optional<ChargingForecast> forecastFor(String stationId, ChargingStationDetails stationDetails,
                                                   Map<String, ChargingPointOccupancy> occupancy) {
        try {
            return forecastService.update(stationId, stationDetails, occupancy);
        } catch (RuntimeException ex) {
            log.warn("Ladesaeulen-Vorhersage fuer {} fehlgeschlagen: {}", stationId, ex.getMessage());
            return Optional.empty();
        }
    }

    private void recordObservation(String stationId, ChargingStationDetails stationDetails) {
        int free = countWithStatus(stationDetails, ChargePointStatus.FREE);
        int occupied = countWithStatus(stationDetails, ChargePointStatus.OCCUPIED);
        Instant now = clock.instant();
        long pollSeconds = properties.getFavoritePollSeconds();
        Instant previous = lastObservedAt.put(stationId, now);
        long observedSeconds = previous == null
                ? pollSeconds
                : Math.min(Math.max(0, Duration.between(previous, now).getSeconds()), pollSeconds);
        if (observedSeconds <= 0) {
            return;
        }
        historyRecorder.recordObservation(stationId, now, (int) observedSeconds, free, occupied);
    }

    private static int countWithStatus(ChargingStationDetails details, ChargePointStatus status) {
        return (int) details.chargePoints().stream().filter(p -> p.status() == status).count();
    }

    /**
     * Erzwungener Abruf (Knopf "Jetzt aktualisieren"). Reicht Fehler durch: 400 bei fehlendem
     * Zuhause (IllegalStateException), 429 bei Mindestabstand, 502 bei Quellenfehler.
     */
    public void refreshNow() {
        if (!properties.isEnabled()) {
            throw new IllegalStateException("Die Ladesaeulen-Anbindung ist deaktiviert (charging.enabled=false).");
        }
        if (!settingsService.getSettings().isConfigured()) {
            throw new IllegalStateException("Es ist kein Zuhause fuer die Ladesaeulen-Uebersicht konfiguriert.");
        }
        Instant now = clock.instant();
        Instant last = lastForcedRefreshAt;
        if (last != null && now.isBefore(last.plus(MIN_FORCED_REFRESH_GAP))) {
            throw new ChargingRateLimitException("Der letzte Abruf war gerade eben. Bitte "
                    + MIN_FORCED_REFRESH_GAP.toSeconds() + " Sekunden warten.");
        }
        lastForcedRefreshAt = now;
        pollArea();
        pollFavorites();
    }

    /**
     * Ein Favorit, dessen Detailabruf gerade fehlschlug, aber noch in der aktuellen Liste
     * steht (wir haben das {@link ChargingFavorite}-Objekt). Bevorzugt den letzten
     * ERFOLGREICHEN Stand aus {@link #lastReported} (behaelt total/maxPowerKw/occupiedSince);
     * nur wenn es den nie gab (allererster Poll dieses Favoriten scheitert), wird unavailable
     * aus dem Favoriten selbst gebaut (stationName/operator). {@link #lastReported} wird hier
     * bewusst NICHT ueberschrieben, damit ein weiterer Fehlschlag weiterhin die reichen
     * Attribute des letzten Erfolgs hat statt sie durch die duenne unavailable-Version zu ersetzen.
     */
    private void reportUnavailable(ChargingFavorite favorite) {
        entityStateService.reportState(unavailableUpdate(lastReported.get(favorite.getStationId()), favorite));
    }

    /**
     * Ein Favorit, der ganz aus der Liste verschwunden ist: kein {@link ChargingFavorite}-Objekt
     * mehr vorhanden, deshalb ausschliesslich aus {@link #lastReported} gebaut. War er nie
     * erfolgreich gemeldet, gibt es nichts zu melden.
     */
    private void reportUnavailable(String stationId) {
        EntityStateUpdate previous = lastReported.get(stationId);
        if (previous == null) {
            return;
        }
        entityStateService.reportState(unavailableUpdate(previous, null));
    }

    /** unavailable MIT erhaltenen Attributen, wenn vorhanden - sonst aus dem Favoriten (siehe Aufrufer). */
    private EntityStateUpdate unavailableUpdate(EntityStateUpdate previous, ChargingFavorite fallback) {
        if (previous != null) {
            return EntityStateUpdate.builder()
                    .entityId(previous.entityId())
                    .domain(previous.domain())
                    .source(previous.source())
                    .sourceRef(previous.sourceRef())
                    .friendlyName(previous.friendlyName())
                    .state("unavailable")
                    .attributes(previous.attributes())
                    .build();
        }
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put("stationName", fallback.getDisplayName());
        if (fallback.getOperator() != null) {
            attributes.put("operator", fallback.getOperator());
        }
        return EntityStateUpdate.builder()
                .entityId(ChargingEntityMapper.entityId(fallback.getStationId()))
                .domain(EntityDomain.SENSOR)
                .source(EntitySource.CHARGING)
                .sourceRef(fallback.getStationId())
                .friendlyName(fallback.getDisplayName() + " frei")
                .state("unavailable")
                .attributes(attributes)
                .build();
    }
}
