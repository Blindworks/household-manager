package com.household.manager.tesla.cost;

import com.household.manager.charging.supercharger.SuperchargerCatalog;
import com.household.manager.charging.supercharger.SuperchargerSite;
import com.household.manager.model.entity.MeterType;
import com.household.manager.model.entity.TeslaCharge;
import com.household.manager.service.MeterCostCalculator;
import com.household.manager.tesla.place.TeslaPlaceMatcher;
import com.household.manager.tesla.place.TeslaPlaceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * The only place that turns a recorded charge into its kind (home / Supercharger / on the road), its saved
 * place and its price per kWh. A saved place with an own price wins over the price of the kind; without a home
 * price the electricity price of the utility prices on the session day applies. Shared by the cost forecast
 * and the charging cost statistics so both always agree.
 */
@Component
@RequiredArgsConstructor
public class TeslaChargePricing {

    private final TeslaCostSettingsService settingsService;
    private final MeterCostCalculator meterCostCalculator;
    private final SuperchargerCatalog superchargerCatalog;
    private final TeslaPlaceService placeService;

    /** A charge with its resolved kind, place ({@code null} = none) and price ({@code null} = unknown). */
    public record PricedCharge(TeslaCharge charge, TeslaCostForecastCalculator.Kind kind,
                               TeslaPlaceMatcher.Place place, Double pricePerKwh) {
    }

    /** Settings, price book, Supercharger sites and places read once for a whole request. */
    public Pricer pricer() {
        TeslaCostSettingsService.Values prices = settingsService.current();
        MeterCostCalculator.PriceBook utility = prices.homePricePerKwh() == null
                ? meterCostCalculator.priceBookFor(MeterType.ELECTRICITY) : null;
        return new Pricer(prices, utility, superchargerCatalog.sites(), placeService.matcher());
    }

    public static final class Pricer {
        private final TeslaCostSettingsService.Values prices;
        private final MeterCostCalculator.PriceBook utility;
        private final List<SuperchargerSite> sites;
        private final TeslaPlaceMatcher places;

        Pricer(TeslaCostSettingsService.Values prices, MeterCostCalculator.PriceBook utility,
               List<SuperchargerSite> sites, TeslaPlaceMatcher places) {
            this.prices = prices;
            this.utility = utility;
            this.sites = sites;
            this.places = places;
        }

        public TeslaCostSettingsService.Values prices() {
            return prices;
        }

        public PricedCharge price(TeslaCharge c) {
            TeslaCostForecastCalculator.Kind kind = TeslaCostForecastCalculator.classify(c.getAtHome(),
                    c.getFastCharger(), c.getLatitude(), c.getLongitude(), sites);
            TeslaPlaceMatcher.Place place = places.at(c.getLatitude(), c.getLongitude()).orElse(null);
            Double price = place != null && place.pricePerKwh() != null ? place.pricePerKwh()
                    : priceOf(kind, c.getStartedAt().toLocalDate());
            return new PricedCharge(c, kind, place, price);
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
