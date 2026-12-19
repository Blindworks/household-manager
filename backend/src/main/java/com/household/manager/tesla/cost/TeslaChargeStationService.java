package com.household.manager.tesla.cost;

import com.household.manager.charging.BoundingBox;
import com.household.manager.charging.ChargingAreaFilter;
import com.household.manager.charging.ChargingFavoriteService;
import com.household.manager.charging.ChargingProperties;
import com.household.manager.charging.ChargingStation;
import com.household.manager.charging.ChargingStationSource;
import com.household.manager.exception.ResourceNotFoundException;
import com.household.manager.model.entity.ChargingFavorite;
import com.household.manager.model.entity.TeslaCharge;
import com.household.manager.repository.ChargingFavoriteRepository;
import com.household.manager.repository.TeslaChargeRepository;
import com.household.manager.tesla.dto.TeslaChargeStationResponse;
import com.household.manager.tesla.dto.TeslaChargesResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Charging station and price of a recorded Tesla charge. A charge is priced by the charging favorite (/charging)
 * within {@link ChargingFavoriteMatcher#MATCH_RADIUS_METERS} of its position; a charge at a station that is no
 * favorite yet can get one: {@link #setPrice} favorites the nearest station of the charging source and stores the
 * price there, so the favorites stay the single source of charging prices (no second price list).
 */
@Service
@RequiredArgsConstructor
public class TeslaChargeStationService {

    /** Search box around the charge: a little more than the match radius. */
    static final double SEARCH_RADIUS_KM = 0.3;
    /** One source request per charge is enough; the station of a past charge does not move. */
    static final Duration LOOKUP_CACHE = Duration.ofMinutes(30);

    private final TeslaChargeRepository chargeRepository;
    private final ChargingFavoriteRepository favoriteRepository;
    private final ChargingFavoriteService favoriteService;
    private final ChargingStationSource source;
    private final ChargingProperties chargingProperties;
    private final TeslaChargePricing pricing;
    private final Clock clock;

    private final Map<Long, CachedLookup> lookups = new ConcurrentHashMap<>();

    /** Adds station, price source, price and cost to every session of the list. */
    public TeslaChargesResponse withPrices(TeslaChargesResponse response) {
        TeslaChargePricing.Pricer pricer = pricing.pricer();
        TeslaCostSettingsService.Values prices = pricer.prices();
        List<TeslaChargesResponse.Charge> charges = response.charges().stream()
                .map(c -> priced(c, pricer, prices)).toList();
        double totalGrid = charges.stream().map(TeslaChargesResponse.Charge::gridKwh).filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue).sum();
        TeslaChargesResponse.Charge current = response.current() == null ? null
                : priced(response.current(), pricer, prices);
        return new TeslaChargesResponse(response.days(), response.count(), response.totalEnergyKwh(),
                Math.round(totalGrid * 10) / 10.0, charges, current);
    }

    private static TeslaChargesResponse.Charge priced(TeslaChargesResponse.Charge c, TeslaChargePricing.Pricer pricer,
                                                      TeslaCostSettingsService.Values prices) {
        TeslaChargePricing.PricedCharge p = pricer.price(TeslaCharge.builder()
                .startedAt(c.startedAt()).latitude(c.latitude()).longitude(c.longitude())
                .atHome(c.atHome()).fastCharger(c.fastCharger()).energyAddedKwh(c.energyAddedKwh()).build());
        boolean stationPrice = p.favorite() != null && p.favorite().pricePerKwh() != null;
        Double grid = c.energyAddedKwh() == null ? null
                : TeslaChargingCostCalculator.gridKwh(c.energyAddedKwh(), !Boolean.TRUE.equals(c.fastCharger()),
                        prices.acLossPercent(), prices.dcLossPercent());
        Double cost = p.pricePerKwh() == null || grid == null ? null
                : Math.round(grid * p.pricePerKwh() * 100) / 100.0;
        return c.priced(p.favorite() == null ? null : p.favorite().stationId(),
                p.favorite() == null ? null : p.favorite().name(),
                p.favorite() == null ? null : p.favorite().operator(),
                p.favorite() == null ? null : p.favorite().address(),
                stationPrice ? "STATION" : p.kind().name(), p.pricePerKwh(),
                grid == null ? null : Math.round(grid * 10) / 10.0, cost);
    }

    /**
     * The station of a charge: its charging favorite, else the nearest station of the charging source within the
     * match radius. 404 for an unknown charge, 400 without position, 502 when the source fails.
     */
    public TeslaChargeStationResponse station(long chargeId) {
        TeslaCharge charge = charge(chargeId);
        TeslaChargePricing.PricedCharge priced = pricing.pricer().price(charge);
        Optional<ChargingFavorite> favorite = Optional.ofNullable(priced.favorite())
                .flatMap(f -> favoriteRepository.findByStationId(f.stationId()));
        if (favorite.isPresent()) {
            ChargingFavorite f = favorite.get();
            return new TeslaChargeStationResponse(chargeId, true, f.getStationId(), f.getDisplayName(),
                    priced.favorite().operator(), priced.favorite().address(), distance(charge, f.getLat(), f.getLon()), true,
                    f.getDirectPricePerKwh() == null ? null : f.getDirectPricePerKwh().doubleValue(),
                    f.getDirectPriceNote(), priced.kind().name());
        }
        return nearestStation(chargeId, charge)
                .map(s -> new TeslaChargeStationResponse(chargeId, true, s.stationId(), s.name(), s.operator(),
                        s.address(), distance(charge, s.lat(), s.lon()), false, null, null, priced.kind().name()))
                .orElse(new TeslaChargeStationResponse(chargeId, false, null, null, null, null, null, false, null,
                        null, priced.kind().name()));
    }

    /**
     * Stores the price of the charge's station: favorites the station if needed, then sets its direct price
     * ({@code null} removes it) and, when given, the operator. 400 when no station of the charging source lies
     * near the charge.
     */
    public TeslaChargeStationResponse setPrice(long chargeId, Double pricePerKwh, String note, String operator) {
        TeslaChargeStationResponse current = station(chargeId);
        if (!current.found()) {
            throw new IllegalArgumentException("Am Ort dieser Ladung ist keine Ladesäule bekannt. Den Preis bitte "
                    + "unter Admin → Tesla für die Art (Supercharger, Unterwegs, Zuhause) eintragen.");
        }
        if (!current.favorite()) {
            TeslaCharge charge = charge(chargeId);
            ChargingStation station = nearestStation(chargeId, charge).orElseThrow();
            favoriteService.addStation(station);
        }
        favoriteService.setDirectPrice(current.stationId(), pricePerKwh, note);
        favoriteService.setOperator(current.stationId(), operator);
        lookups.remove(chargeId);
        return station(chargeId);
    }

    private TeslaCharge charge(long chargeId) {
        TeslaCharge charge = chargeRepository.findById(chargeId)
                .orElseThrow(() -> new ResourceNotFoundException("Unbekannter Ladevorgang: " + chargeId));
        if (charge.getLatitude() == null || charge.getLongitude() == null) {
            throw new IllegalArgumentException("Für diesen Ladevorgang ist keine Position aufgezeichnet.");
        }
        return charge;
    }

    private Optional<ChargingStation> nearestStation(long chargeId, TeslaCharge charge) {
        Instant now = clock.instant();
        CachedLookup cached = lookups.get(chargeId);
        if (cached != null && now.isBefore(cached.at().plus(LOOKUP_CACHE))) {
            return cached.station();
        }
        if (!chargingProperties.isEnabled()) {
            return Optional.empty();
        }
        double lat = charge.getLatitude();
        double lon = charge.getLongitude();
        Optional<ChargingStation> nearest = source.searchArea(BoundingBox.around(lat, lon, SEARCH_RADIUS_KM), 0)
                .stream()
                .filter(s -> ChargingAreaFilter.distanceMeters(lat, lon, s.lat(), s.lon())
                        <= ChargingFavoriteMatcher.MATCH_RADIUS_METERS)
                .min(Comparator.comparingDouble(s -> ChargingAreaFilter.distanceMeters(lat, lon, s.lat(), s.lon())));
        lookups.put(chargeId, new CachedLookup(nearest, now));
        return nearest;
    }

    private static Long distance(TeslaCharge charge, double lat, double lon) {
        return Math.round(ChargingAreaFilter.distanceMeters(charge.getLatitude(), charge.getLongitude(), lat, lon));
    }

    private record CachedLookup(Optional<ChargingStation> station, Instant at) {
    }
}
