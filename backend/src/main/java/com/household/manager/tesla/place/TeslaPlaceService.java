package com.household.manager.tesla.place;

import com.household.manager.audit.AuditService;
import com.household.manager.exception.ResourceNotFoundException;
import com.household.manager.model.entity.TeslaPlace;
import com.household.manager.repository.TeslaPlaceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Saved places of the Tesla (Admin → Tesla → Orte). Drives, charges, parking and sentry periods show the
 * place name on read (so a new place also names older history), the entity
 * {@code sensor.tesla_<vin>_place} carries the current one, and the cost forecast and charging cost statistics
 * use a place's own price (and show its charger power).
 * {@link #matcher()} never throws: without readable places nothing is named.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TeslaPlaceService {

    public static final int MAX_NAME_LENGTH = 60;
    public static final int MIN_RADIUS_METERS = 25;
    public static final int MAX_RADIUS_METERS = 10_000;
    public static final int DEFAULT_RADIUS_METERS = 150;
    public static final double MAX_PRICE = 2;
    public static final double MIN_CHARGER_POWER_KW = 1;
    public static final double MAX_CHARGER_POWER_KW = 400;
    public static final int MAX_PLACES = 100;
    /** State values of the place entity that a place name must not take. */
    static final Set<String> RESERVED_NAMES = Set.of("away", "unknown", "unavailable");

    private final TeslaPlaceRepository repository;
    private final AuditService auditService;

    public List<TeslaPlace> list() {
        return repository.findAllByOrderByNameAsc();
    }

    public TeslaPlaceMatcher matcher() {
        try {
            return new TeslaPlaceMatcher(list().stream().map(TeslaPlaceService::toPlace).toList());
        } catch (Exception ex) {
            log.warn("Tesla places not readable: {}", ex.getMessage());
            return TeslaPlaceMatcher.EMPTY;
        }
    }

    public TeslaPlace create(String name, Double latitude, Double longitude, Integer radiusMeters, Double pricePerKwh,
                             Double chargerPowerKw) {
        if (repository.count() >= MAX_PLACES) {
            throw new IllegalArgumentException("Es sind höchstens " + MAX_PLACES + " Orte möglich.");
        }
        TeslaPlace place = new TeslaPlace();
        apply(place, null, name, latitude, longitude, radiusMeters, pricePerKwh, chargerPowerKw);
        TeslaPlace saved = repository.save(place);
        auditService.record("tesla.place.create", describe(saved));
        return saved;
    }

    public TeslaPlace update(long id, String name, Double latitude, Double longitude, Integer radiusMeters,
                             Double pricePerKwh, Double chargerPowerKw) {
        TeslaPlace place = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ort nicht gefunden."));
        apply(place, id, name, latitude, longitude, radiusMeters, pricePerKwh, chargerPowerKw);
        TeslaPlace saved = repository.save(place);
        auditService.record("tesla.place.update", describe(saved));
        return saved;
    }

    public void delete(long id) {
        TeslaPlace place = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ort nicht gefunden."));
        repository.delete(place);
        auditService.record("tesla.place.delete", describe(place));
    }

    private void apply(TeslaPlace place, Long id, String name, Double latitude, Double longitude,
                       Integer radiusMeters, Double pricePerKwh, Double chargerPowerKw) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty() || trimmed.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Der Name muss 1 bis " + MAX_NAME_LENGTH + " Zeichen lang sein.");
        }
        if (RESERVED_NAMES.contains(trimmed.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Dieser Name ist reserviert.");
        }
        boolean duplicate = list().stream()
                .anyMatch(p -> !p.getId().equals(id) && p.getName().equalsIgnoreCase(trimmed));
        if (duplicate) {
            throw new IllegalArgumentException("Es gibt schon einen Ort mit diesem Namen.");
        }
        if (latitude == null || !Double.isFinite(latitude) || Math.abs(latitude) > 90
                || longitude == null || !Double.isFinite(longitude) || Math.abs(longitude) > 180) {
            throw new IllegalArgumentException("Bitte einen Punkt auf der Karte wählen.");
        }
        int radius = radiusMeters == null ? DEFAULT_RADIUS_METERS : radiusMeters;
        if (radius < MIN_RADIUS_METERS || radius > MAX_RADIUS_METERS) {
            throw new IllegalArgumentException(
                    "Der Radius muss zwischen " + MIN_RADIUS_METERS + " und " + MAX_RADIUS_METERS + " m liegen.");
        }
        if (pricePerKwh != null && !(Double.isFinite(pricePerKwh) && pricePerKwh >= 0 && pricePerKwh <= MAX_PRICE)) {
            throw new IllegalArgumentException("Der Preis muss zwischen 0 und 2 €/kWh liegen.");
        }
        if (chargerPowerKw != null && !(Double.isFinite(chargerPowerKw)
                && chargerPowerKw >= MIN_CHARGER_POWER_KW && chargerPowerKw <= MAX_CHARGER_POWER_KW)) {
            throw new IllegalArgumentException("Die Ladeleistung muss zwischen 1 und 400 kW liegen.");
        }
        place.setName(trimmed);
        place.setLatitude(round(latitude, 1_000_000));
        place.setLongitude(round(longitude, 1_000_000));
        place.setRadiusMeters(radius);
        place.setPricePerKwh(pricePerKwh == null ? null : round(pricePerKwh, 1000));
        place.setChargerPowerKw(chargerPowerKw == null ? null : round(chargerPowerKw, 10));
    }

    private static double round(double value, int scale) {
        return Math.round(value * scale) / (double) scale;
    }

    private static String describe(TeslaPlace p) {
        return p.getName() + " (" + p.getLatitude() + ", " + p.getLongitude() + ", " + p.getRadiusMeters() + " m"
                + (p.getPricePerKwh() == null ? "" : ", " + p.getPricePerKwh() + " €/kWh")
                + (p.getChargerPowerKw() == null ? "" : ", " + p.getChargerPowerKw() + " kW") + ")";
    }

    static TeslaPlaceMatcher.Place toPlace(TeslaPlace p) {
        return new TeslaPlaceMatcher.Place(p.getId(), p.getName(), p.getLatitude(), p.getLongitude(),
                p.getRadiusMeters(), p.getPricePerKwh(), p.getChargerPowerKw());
    }
}
