package com.household.manager.tesla.cost;

import com.household.manager.charging.ChargePoint;
import com.household.manager.charging.ChargingSnapshot;
import com.household.manager.charging.ChargingStation;
import com.household.manager.charging.supercharger.SuperchargerCatalog;
import com.household.manager.charging.supercharger.SuperchargerSite;
import com.household.manager.model.entity.ChargingFavorite;
import com.household.manager.model.entity.MeterType;
import com.household.manager.model.entity.TeslaCharge;
import com.household.manager.repository.ChargingFavoriteRepository;
import com.household.manager.service.MeterCostCalculator;
import com.household.manager.tesla.place.TeslaPlaceMatcher;
import com.household.manager.tesla.place.TeslaPlaceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * The only place that turns a recorded charge into its kind (home / Supercharger / on the road), its charging
 * favorite, its saved place and its price per kWh. A charging favorite (/charging) with a direct price wins over
 * the price of the kind; without a home price the electricity price of the utility prices on the session day
 * applies. Saved Tesla places only name a charge, they carry no price. Shared by the cost forecast and the
 * charging cost statistics so both always agree.
 */
@Component
@RequiredArgsConstructor
public class TeslaChargePricing {

    private final TeslaCostSettingsService settingsService;
    private final MeterCostCalculator meterCostCalculator;
    private final SuperchargerCatalog superchargerCatalog;
    private final TeslaPlaceService placeService;
    private final ChargingFavoriteRepository favoriteRepository;
    private final ChargingSnapshot chargingSnapshot;

    /**
     * A charge with its resolved kind, charging favorite and saved place ({@code null} = none) and price
     * ({@code null} = unknown).
     */
    public record PricedCharge(TeslaCharge charge, TeslaCostForecastCalculator.Kind kind,
                               ChargingFavoriteMatcher.Favorite favorite, TeslaPlaceMatcher.Place place,
                               Double pricePerKwh) {
    }

    /** Settings, price book, Supercharger sites, favorites and places read once for a whole request. */
    public Pricer pricer() {
        TeslaCostSettingsService.Values prices = settingsService.current();
        MeterCostCalculator.PriceBook utility = prices.homePricePerKwh() == null
                ? meterCostCalculator.priceBookFor(MeterType.ELECTRICITY) : null;
        return new Pricer(prices, utility, superchargerCatalog.sites(), favoriteMatcher(), placeService.matcher());
    }

    private ChargingFavoriteMatcher favoriteMatcher() {
        return new ChargingFavoriteMatcher(favoriteRepository.findAllByOrderByCreatedAtAscIdAsc().stream()
                .map(f -> new ChargingFavoriteMatcher.Favorite(f.getStationId(), f.getDisplayName(), f.getLat(),
                        f.getLon(), f.getDirectPricePerKwh() == null ? null : f.getDirectPricePerKwh().doubleValue(),
                        chargerPowerKw(f), operator(f), address(f)))
                .toList());
    }

    /** Stored operator (editable), else the one of the charging source. */
    private String operator(ChargingFavorite favorite) {
        if (favorite.getOperator() != null && !favorite.getOperator().isBlank()) {
            return favorite.getOperator();
        }
        return chargingSnapshot.station(favorite.getStationId()).map(ChargingStation::operator).orElse(null);
    }

    /** Address of the charging source, else the stored one. */
    private String address(ChargingFavorite favorite) {
        return chargingSnapshot.station(favorite.getStationId()).map(ChargingStation::address)
                .filter(a -> !a.isBlank()).orElse(favorite.getAddress());
    }

    /** Max power of the station as the charging source reports it; {@code null} while it is not polled yet. */
    private Double chargerPowerKw(ChargingFavorite favorite) {
        return chargingSnapshot.station(favorite.getStationId()).map(ChargingStation::maxPowerKw)
                .or(() -> chargingSnapshot.details(favorite.getStationId())
                        .flatMap(d -> d.chargePoints().stream().map(ChargePoint::maxPowerKw)
                                .filter(Objects::nonNull).max(Double::compare)))
                .orElse(null);
    }

    public static final class Pricer {
        private final TeslaCostSettingsService.Values prices;
        private final MeterCostCalculator.PriceBook utility;
        private final List<SuperchargerSite> sites;
        private final ChargingFavoriteMatcher favorites;
        private final TeslaPlaceMatcher places;

        Pricer(TeslaCostSettingsService.Values prices, MeterCostCalculator.PriceBook utility,
               List<SuperchargerSite> sites, ChargingFavoriteMatcher favorites, TeslaPlaceMatcher places) {
            this.prices = prices;
            this.utility = utility;
            this.sites = sites;
            this.favorites = favorites;
            this.places = places;
        }

        public TeslaCostSettingsService.Values prices() {
            return prices;
        }

        public PricedCharge price(TeslaCharge c) {
            TeslaCostForecastCalculator.Kind kind = TeslaCostForecastCalculator.classify(c.getAtHome(),
                    c.getFastCharger(), c.getLatitude(), c.getLongitude(), sites);
            ChargingFavoriteMatcher.Favorite favorite = favorites.at(c.getLatitude(), c.getLongitude()).orElse(null);
            TeslaPlaceMatcher.Place place = places.at(c.getLatitude(), c.getLongitude()).orElse(null);
            Double price = favorite != null && favorite.pricePerKwh() != null ? favorite.pricePerKwh()
                    : priceOf(kind, c.getStartedAt().toLocalDate());
            return new PricedCharge(c, kind, favorite, place, price);
        }

        /** Home price valid today: the setting, else the utility electricity price; {@code null} = unknown. */
        public Double homePriceNow(LocalDate today) {
            return priceOf(TeslaCostForecastCalculator.Kind.HOME, today);
        }

        private Double priceOf(TeslaCostForecastCalculator.Kind kind, LocalDate date) {
            return switch (kind) {
                case HOME -> prices.homePricePerKwh() != null ? prices.homePricePerKwh()
                        : utility.costOf(BigDecimal.ONE, date).map(BigDecimal::doubleValue).orElse(null);
                case SUPERCHARGER -> prices.superchargerPricePerKwh();
                case OTHER -> prices.otherPricePerKwh();
            };
        }
    }
}
