package com.household.manager.tesla.place;

import com.household.manager.tractive.GeoZone;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The only rule for "the car is at a saved place" (pure): a position lies in a place when its distance to
 * the center is at most the radius. When places overlap, the nearest center wins, then the smaller radius.
 * Without a position there is no place.
 */
public final class TeslaPlaceMatcher {

    public static final TeslaPlaceMatcher EMPTY = new TeslaPlaceMatcher(List.of());

    /** A place as the matcher sees it; {@code pricePerKwh}/{@code chargerPowerKw} {@code null} = not set. */
    public record Place(long id, String name, double latitude, double longitude, int radiusMeters,
                        Double pricePerKwh, Double chargerPowerKw) {

        public Place(long id, String name, double latitude, double longitude, int radiusMeters, Double pricePerKwh) {
            this(id, name, latitude, longitude, radiusMeters, pricePerKwh, null);
        }
    }

    private final List<Place> places;

    public TeslaPlaceMatcher(List<Place> places) {
        this.places = List.copyOf(places);
    }

    public List<Place> places() {
        return places;
    }

    public boolean isEmpty() {
        return places.isEmpty();
    }

    public Optional<Place> at(Double latitude, Double longitude) {
        if (latitude == null || longitude == null || places.isEmpty()) {
            return Optional.empty();
        }
        return places.stream()
                .map(p -> new Hit(p, GeoZone.distanceMeters(latitude, longitude, p.latitude(), p.longitude())))
                .filter(h -> h.distance() <= h.place().radiusMeters())
                .min(Comparator.comparingDouble(Hit::distance).thenComparingInt(h -> h.place().radiusMeters()))
                .map(Hit::place);
    }

    /** Name of the place at the position, {@code null} when none. */
    public String nameAt(Double latitude, Double longitude) {
        return at(latitude, longitude).map(Place::name).orElse(null);
    }

    private record Hit(Place place, double distance) {
    }
}
