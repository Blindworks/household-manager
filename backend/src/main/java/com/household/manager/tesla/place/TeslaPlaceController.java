package com.household.manager.tesla.place;

import com.household.manager.model.entity.TeslaPlace;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Saved places, ADMIN via the existing {@code /v1/tesla/settings/**} matcher (also reading). */
@RestController
@RequiredArgsConstructor
public class TeslaPlaceController {

    private final TeslaPlaceService placeService;

    public record PlaceRequest(String name, Double latitude, Double longitude, Integer radiusMeters,
                               Double pricePerKwh, Double chargerPowerKw) {
    }

    public record PlaceResponse(long id, String name, double latitude, double longitude, int radiusMeters,
                                Double pricePerKwh, Double chargerPowerKw) {
    }

    public record PlacesResponse(List<PlaceResponse> places, int minRadiusMeters, int maxRadiusMeters,
                                 int defaultRadiusMeters, double maxPrice, double minChargerPowerKw,
                                 double maxChargerPowerKw) {
    }

    @GetMapping("/v1/tesla/settings/places")
    public PlacesResponse list() {
        return new PlacesResponse(placeService.list().stream().map(TeslaPlaceController::toResponse).toList(),
                TeslaPlaceService.MIN_RADIUS_METERS, TeslaPlaceService.MAX_RADIUS_METERS,
                TeslaPlaceService.DEFAULT_RADIUS_METERS, TeslaPlaceService.MAX_PRICE,
                TeslaPlaceService.MIN_CHARGER_POWER_KW, TeslaPlaceService.MAX_CHARGER_POWER_KW);
    }

    @PostMapping("/v1/tesla/settings/places")
    @ResponseStatus(HttpStatus.CREATED)
    public PlaceResponse create(@RequestBody PlaceRequest request) {
        return toResponse(placeService.create(request.name(), request.latitude(), request.longitude(),
                request.radiusMeters(), request.pricePerKwh(), request.chargerPowerKw()));
    }

    @PutMapping("/v1/tesla/settings/places/{id}")
    public PlaceResponse update(@PathVariable long id, @RequestBody PlaceRequest request) {
        return toResponse(placeService.update(id, request.name(), request.latitude(), request.longitude(),
                request.radiusMeters(), request.pricePerKwh(), request.chargerPowerKw()));
    }

    @DeleteMapping("/v1/tesla/settings/places/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) {
        placeService.delete(id);
    }

    private static PlaceResponse toResponse(TeslaPlace p) {
        return new PlaceResponse(p.getId(), p.getName(), p.getLatitude(), p.getLongitude(), p.getRadiusMeters(),
                p.getPricePerKwh(), p.getChargerPowerKw());
    }
}
