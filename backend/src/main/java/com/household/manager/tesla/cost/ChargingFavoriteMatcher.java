package com.household.manager.tesla.cost;

import com.household.manager.tractive.GeoZone;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The only rule for "this Tesla charge happened at a charging favorite" (pure): the charge position lies at most
 * {@link #MATCH_RADIUS_METERS} from the station position, the nearest favorite wins. The favorites of the
 * charging view (/charging, /tablet/charging) are the single source of a charge's own price and charger power.
 */
public final class ChargingFavoriteMatcher {

    /** The car parks right at the charger; GPS and station coordinates rarely differ by more than this. */
    public static final double MATCH_RADIUS_METERS = 150;

    /**
     * A favorite as the matcher sees it; {@code pricePerKwh}/{@code chargerPowerKw}/{@code operator}/{@code address}
     * {@code null} = unknown.
     */
    public record Favorite(String stationId, String name, double latitude, double longitude, Double pricePerKwh,
                           Double chargerPowerKw, String operator, String address) {

        public Favorite(String stationId, String name, double latitude, double longitude, Double pricePerKwh,
                        Double chargerPowerKw) {
            this(stationId, name, latitude, longitude, pricePerKwh, chargerPowerKw, null, null);
        }

        /** "Operator · name" for lists of charging places; just the name without operator. */
        public String label() {
            return operator == null || operator.isBlank() ? name : operator + " · " + name;
        }
    }

    private final List<Favorite> favorites;

    public ChargingFavoriteMatcher(List<Favorite> favorites) {
        this.favorites = List.copyOf(favorites);
    }

    public Optional<Favorite> at(Double latitude, Double longitude) {
        if (latitude == null || longitude == null || favorites.isEmpty()) {
            return Optional.empty();
        }
        return favorites.stream()
                .map(f -> new Hit(f, GeoZone.distanceMeters(latitude, longitude, f.latitude(), f.longitude())))
                .filter(h -> h.distance() <= MATCH_RADIUS_METERS)
                .min(Comparator.comparingDouble(Hit::distance))
                .map(Hit::favorite);
    }

    private record Hit(Favorite favorite, double distance) {
    }
}
