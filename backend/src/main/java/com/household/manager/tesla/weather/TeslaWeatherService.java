package com.household.manager.tesla.weather;

import com.household.manager.entitystate.EntityDomain;
import com.household.manager.entitystate.EntitySource;
import com.household.manager.entitystate.EntityStateService;
import com.household.manager.entitystate.EntityStateUpdate;
import com.household.manager.systemlog.SystemJobMonitor;
import com.household.manager.tesla.TeslaEntityMapper;
import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.TeslaVehicleSnapshot;
import com.household.manager.tesla.dto.TeslaWeatherResponse;
import com.household.manager.tesla.place.TeslaPlaceService;
import com.household.manager.tractive.GeoZone;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Weather at the car's last known position. Uses the position from the regular Tesla poll (no extra
 * Tesla request) and reads Bright Sky (DWD) at most every {@link #MAX_AGE}, sooner when the car moved more
 * than {@link #MOVED_METERS}. Reports {@code binary_sensor.tesla_<vin>_frost} and
 * {@code binary_sensor.tesla_<vin>_rain} for flows (rules in {@link TeslaWeatherEvaluator}).
 * A failed read keeps the last data; after {@link #FAILURES_BEFORE_UNAVAILABLE} failures in a row the
 * entities go {@code unavailable} with their attributes kept. Never throws from the tick.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TeslaWeatherService {

    static final Duration MAX_AGE = Duration.ofMinutes(30);
    static final double MOVED_METERS = 2000;
    static final int FAILURES_BEFORE_UNAVAILABLE = 3;
    static final Duration STALE_AFTER = Duration.ofMinutes(90);
    private static final DateTimeFormatter ATTRIBUTE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private final BrightSkyWeatherClient client;
    private final TeslaVehicleService vehicleService;
    private final TeslaWeatherSettingsService settingsService;
    private final TeslaPlaceService placeService;
    private final EntityStateService entityStateService;
    private final SystemJobMonitor jobMonitor;
    private final Clock clock;

    private TeslaWeatherSnapshot snapshot;
    private int failures;
    private String lastError;
    private List<EntityStateUpdate> lastUpdates = List.of();

    @Scheduled(fixedDelayString = "${tesla.weather.tick-ms:300000}",
            initialDelayString = "${tesla.weather.initial-delay-ms:90000}")
    public void tick() {
        try {
            String inactive = update();
            if (inactive != null) {
                jobMonitor.reportInactive(inactive);
            } else if (failures > 0) {
                jobMonitor.reportFailure(lastError);
            }
        } catch (Exception ex) {
            log.warn("Tesla weather tick failed: {}", ex.getMessage());
            jobMonitor.reportFailure(ex.getMessage());
        }
    }

    /** Fetches when due and reports the entities; returns a reason when there is nothing to do. */
    synchronized String update() {
        TeslaWeatherSettingsService.Values settings = settingsService.current();
        if (!settings.enabled()) {
            markUnavailable();
            return "Wetter am Auto ausgeschaltet";
        }
        if (!vehicleService.isConfigured()) {
            markUnavailable();
            return "Tesla nicht eingerichtet";
        }
        TeslaVehicleSnapshot vehicle = vehicleService.currentVehicle();
        if (vehicle == null || vehicle.latitude() == null || vehicle.longitude() == null) {
            return snapshot == null ? "Position des Autos unbekannt" : null;
        }
        Instant now = clock.instant();
        if (isDue(vehicle.latitude(), vehicle.longitude(), now)) {
            try {
                snapshot = client.fetch(vehicle.latitude(), vehicle.longitude(), now);
                failures = 0;
                lastError = null;
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return null;
            } catch (Exception ex) {
                failures++;
                lastError = "Wetter am Auto nicht abrufbar: " + ex.getMessage();
                log.warn("Tesla weather read failed ({} in a row): {}", failures, ex.getMessage());
                if (failures >= FAILURES_BEFORE_UNAVAILABLE) {
                    markUnavailable();
                    return null;
                }
            }
        }
        report(vehicle, settings.frostThresholdC(), now);
        return null;
    }

    /** Re-evaluates the entities with new settings, without a weather read. */
    public synchronized void onSettingsChanged() {
        TeslaWeatherSettingsService.Values settings = settingsService.current();
        if (!settings.enabled()) {
            markUnavailable();
            return;
        }
        TeslaVehicleSnapshot vehicle = vehicleService.currentVehicle();
        if (vehicle != null && failures < FAILURES_BEFORE_UNAVAILABLE) {
            report(vehicle, settings.frostThresholdC(), clock.instant());
        }
    }

    public synchronized TeslaWeatherResponse view() {
        TeslaWeatherSettingsService.Values settings = settingsService.current();
        if (!settings.enabled()) {
            return empty(false, "Wetter am Auto ist ausgeschaltet.", settings);
        }
        if (snapshot == null) {
            String message = !vehicleService.isConfigured() ? "Tesla ist nicht eingerichtet."
                    : lastError != null ? lastError
                    : "Noch keine Wetterdaten – die Position des Autos wird mit dem nächsten Abruf übernommen.";
            return empty(true, message, settings);
        }
        Instant now = clock.instant();
        TeslaWeatherEvaluator.Assessment assessment =
                TeslaWeatherEvaluator.assess(snapshot.hours(), now, settings.frostThresholdC());
        if (assessment == null) {
            return empty(true, "Keine Wetterdaten für die Position des Autos.", settings);
        }
        TeslaWeatherSnapshot.Station station = station(assessment.current());
        List<TeslaWeatherResponse.Hour> hours = TeslaWeatherEvaluator.upcoming(snapshot.hours(), now).stream()
                .map(this::toHour).toList();
        LocalDate today = LocalDate.ofInstant(now, clock.getZone());
        List<TeslaWeatherResponse.Day> days = TeslaWeatherEvaluator.days(snapshot.hours(), clock.getZone(), today)
                .stream()
                .map(d -> new TeslaWeatherResponse.Day(d.date(), d.temperatureMin(), d.temperatureMax(),
                        d.precipitation(), d.icon()))
                .toList();
        return new TeslaWeatherResponse(true, true, failures > 0 ? lastError : null, local(snapshot.fetchedAt()),
                Duration.between(snapshot.fetchedAt(), now).compareTo(STALE_AFTER) > 0,
                snapshot.latitude(), snapshot.longitude(),
                placeService.matcher().nameAt(snapshot.latitude(), snapshot.longitude()),
                station == null ? null : station.name(), station == null ? null : station.distanceKm(),
                toHour(assessment.current()), assessment.frost(), assessment.rain(),
                local(assessment.frostExpectedAt()), local(assessment.rainExpectedAt()),
                assessment.minTemperatureNext12h(), settings.frostThresholdC(), hours, days);
    }

    private boolean isDue(double latitude, double longitude, Instant now) {
        if (snapshot == null || failures > 0) {
            return true;
        }
        if (Duration.between(snapshot.fetchedAt(), now).compareTo(MAX_AGE) >= 0) {
            return true;
        }
        return GeoZone.distanceMeters(snapshot.latitude(), snapshot.longitude(), latitude, longitude) > MOVED_METERS;
    }

    private void report(TeslaVehicleSnapshot vehicle, double frostThresholdC, Instant now) {
        if (snapshot == null) {
            return;
        }
        TeslaWeatherEvaluator.Assessment assessment =
                TeslaWeatherEvaluator.assess(snapshot.hours(), now, frostThresholdC);
        if (assessment == null) {
            return;
        }
        List<EntityStateUpdate> updates = map(vehicle, assessment, frostThresholdC);
        for (EntityStateUpdate update : updates) {
            try {
                entityStateService.reportState(update);
            } catch (Exception ex) {
                log.warn("Tesla weather entity {} not reported: {}", update.entityId(), ex.getMessage());
            }
        }
        lastUpdates = updates;
    }

    List<EntityStateUpdate> map(TeslaVehicleSnapshot vehicle, TeslaWeatherEvaluator.Assessment assessment,
                                double frostThresholdC) {
        String vin = vehicle.vin();
        String name = vehicle.displayName() != null ? vehicle.displayName() : "Tesla";
        TeslaWeatherHour current = assessment.current();
        Map<String, Object> common = new HashMap<>();
        TeslaWeatherSnapshot.Station station = station(current);
        if (station != null && station.name() != null) {
            common.put("stationName", station.name());
        }
        common.put("measuredAt", attributeTime(current.time()));
        common.put("latitude", snapshot.latitude());
        common.put("longitude", snapshot.longitude());

        Map<String, Object> frost = new HashMap<>(common);
        putIfPresent(frost, "temperature", current.temperature());
        putIfPresent(frost, "minTemperatureNext12h", assessment.minTemperatureNext12h());
        putIfPresent(frost, "frostExpectedAt", attributeTime(assessment.frostExpectedAt()));
        frost.put("frostThresholdC", frostThresholdC);

        Map<String, Object> rain = new HashMap<>(common);
        putIfPresent(rain, "precipitation", current.precipitation());
        putIfPresent(rain, "condition", current.condition());
        putIfPresent(rain, "rainExpectedAt", attributeTime(assessment.rainExpectedAt()));

        List<EntityStateUpdate> updates = new ArrayList<>();
        updates.add(update(EntityDomain.BINARY_SENSOR, vin, "frost", name + " Frost am Auto",
                assessment.frost() ? "on" : "off", frost));
        updates.add(update(EntityDomain.BINARY_SENSOR, vin, "rain", name + " Regen am Auto",
                assessment.rain() ? "on" : "off", rain));
        return updates;
    }

    private void markUnavailable() {
        List<EntityStateUpdate> marked = new ArrayList<>();
        for (EntityStateUpdate update : lastUpdates) {
            EntityStateUpdate unavailable = EntityStateUpdate.builder()
                    .entityId(update.entityId()).domain(update.domain()).source(update.source())
                    .sourceRef(update.sourceRef()).friendlyName(update.friendlyName())
                    .state("unavailable").attributes(update.attributes()).build();
            if (!"unavailable".equals(update.state())) {
                try {
                    entityStateService.reportState(unavailable);
                } catch (Exception ex) {
                    log.warn("Tesla weather entity {} not marked unavailable: {}", update.entityId(), ex.getMessage());
                }
            }
            marked.add(unavailable);
        }
        lastUpdates = marked;
    }

    private TeslaWeatherSnapshot.Station station(TeslaWeatherHour hour) {
        return hour.sourceId() == null ? null : snapshot.stations().get(hour.sourceId());
    }

    private TeslaWeatherResponse.Hour toHour(TeslaWeatherHour hour) {
        return new TeslaWeatherResponse.Hour(local(hour.time()), hour.temperature(), hour.precipitation(),
                hour.precipitationProbability(), hour.condition(), hour.icon(), hour.windSpeed(), hour.windGust(),
                hour.cloudCover(), hour.humidity());
    }

    private TeslaWeatherResponse empty(boolean enabled, String message, TeslaWeatherSettingsService.Values settings) {
        return new TeslaWeatherResponse(enabled, false, message, null, null, null, null, null, null, null, null,
                null, null, null, null, null, settings.frostThresholdC(), List.of(), List.of());
    }

    private LocalDateTime local(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, clock.getZone());
    }

    private String attributeTime(Instant instant) {
        return instant == null ? null : local(instant).format(ATTRIBUTE_TIME);
    }

    private static EntityStateUpdate update(EntityDomain domain, String vin, String suffix, String name,
                                            String state, Map<String, Object> attributes) {
        return EntityStateUpdate.builder()
                .entityId(TeslaEntityMapper.entityId(domain, vin, suffix))
                .domain(domain)
                .source(EntitySource.TESLA)
                .sourceRef(vin)
                .friendlyName(name)
                .state(state)
                .attributes(attributes)
                .build();
    }

    private static void putIfPresent(Map<String, Object> map, String key, Object value) {
        if (value != null) {
            map.put(key, value);
        }
    }
}
