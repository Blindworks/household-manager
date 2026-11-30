package com.household.manager.tesla.navigation;

import com.household.manager.model.entity.TeslaPlace;
import com.household.manager.tesla.TeslaDestination;
import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.dto.TeslaStatusResponse;
import com.household.manager.tesla.place.TeslaPlaceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Sends a navigation destination to the car (one billed command, wakes the car). The only place
 * that turns a request (address, saved place id, or a flow's free text) into a {@link TeslaDestination}.
 */
@Service
@RequiredArgsConstructor
public class TeslaNavigationService {

    private final TeslaPlaceService placeService;
    private final TeslaVehicleService vehicleService;

    /** Saved places to choose from on the Tesla page, by name. */
    public List<TeslaPlace> places() {
        return placeService.list();
    }

    /**
     * Sends a saved place (when {@code placeId} is set) or a free-text address.
     *
     * @throws IllegalArgumentException when both or neither are given, the place is unknown or the address invalid (400)
     */
    public TeslaStatusResponse send(String address, Long placeId) {
        return send(address, placeId, null, null, null);
    }

    /**
     * Like {@link #send(String, Long)}, or coordinates labelled with {@code name} (a nearby
     * charging site) when {@code latitude}/{@code longitude} are set.
     *
     * @throws IllegalArgumentException when not exactly one kind is given or a value is invalid (400)
     */
    public TeslaStatusResponse send(String address, Long placeId, Double latitude, Double longitude, String name) {
        boolean hasAddress = address != null && !address.isBlank();
        boolean hasCoordinates = latitude != null || longitude != null;
        int given = (hasAddress ? 1 : 0) + (placeId != null ? 1 : 0) + (hasCoordinates ? 1 : 0);
        if (given != 1) {
            throw new IllegalArgumentException("Bitte entweder eine Adresse oder einen gespeicherten Ort angeben.");
        }
        if (hasCoordinates) {
            return vehicleService.navigate(coordinates(latitude, longitude, name));
        }
        TeslaDestination destination = placeId != null
                ? placeService.list().stream()
                        .filter(place -> placeId.equals(place.getId()))
                        .findFirst()
                        .map(TeslaNavigationService::toDestination)
                        .orElseThrow(() -> new IllegalArgumentException("Ort nicht gefunden."))
                : TeslaDestination.ofAddress(address);
        return vehicleService.navigate(destination);
    }

    /**
     * Destination for a flow: a saved place when the text equals its name (ignoring case),
     * otherwise the text as address.
     */
    public TeslaDestination resolve(String text) {
        return findPlace(text).map(TeslaNavigationService::toDestination)
                .orElseGet(() -> TeslaDestination.ofAddress(text));
    }

    private Optional<TeslaPlace> findPlace(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        String name = text.trim().toLowerCase(Locale.ROOT);
        return placeService.list().stream()
                .filter(place -> place.getName() != null && place.getName().trim().toLowerCase(Locale.ROOT).equals(name))
                .findFirst();
    }

    private static TeslaDestination coordinates(Double latitude, Double longitude, String name) {
        if (latitude == null || longitude == null || !Double.isFinite(latitude) || !Double.isFinite(longitude)
                || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) {
            throw new IllegalArgumentException("Ungültige Koordinaten.");
        }
        String label = name == null || name.isBlank() ? "Ziel" : name.trim();
        if (label.length() > TeslaDestination.MAX_ADDRESS_LENGTH) {
            throw new IllegalArgumentException("Der Name ist zu lang.");
        }
        return TeslaDestination.ofCoordinates(label, latitude, longitude);
    }

    private static TeslaDestination toDestination(TeslaPlace place) {
        return TeslaDestination.ofCoordinates(place.getName(), place.getLatitude(), place.getLongitude());
    }
}
