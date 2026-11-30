package com.household.manager.tesla.cost;

import com.household.manager.charging.supercharger.SuperchargerCatalog;
import com.household.manager.charging.supercharger.SuperchargerSite;
import com.household.manager.model.entity.MeterType;
import com.household.manager.model.entity.TeslaCharge;
import com.household.manager.model.entity.TeslaDrive;
import com.household.manager.repository.TeslaChargeRepository;
import com.household.manager.repository.TeslaDriveRepository;
import com.household.manager.service.MeterCostCalculator;
import com.household.manager.tesla.dto.TeslaCostForecastResponse;
import com.household.manager.tesla.place.TeslaPlaceMatcher;
import com.household.manager.tesla.place.TeslaPlaceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Charging cost forecast of the Tesla, derived on read from the recorded charges ({@code tesla_charge}) and
 * drives ({@code tesla_drive}) of the last days and the prices from Admin → Tesla. No own table, no Tesla
 * request. The rule lives in {@link TeslaCostForecastCalculator}. A session inside a saved place with its own price
 * uses that price instead of the price of its kind.
 */
@Service
@RequiredArgsConstructor
public class TeslaCostForecastService {

    public static final int DEFAULT_DAYS = 30;
    public static final int MAX_DAYS = 365;

    private final TeslaChargeRepository chargeRepository;
    private final TeslaDriveRepository driveRepository;
    private final TeslaCostSettingsService settingsService;
    private final MeterCostCalculator meterCostCalculator;
    private final SuperchargerCatalog superchargerCatalog;
    private final TeslaPlaceService placeService;
    private final Clock clock;

    public TeslaCostForecastResponse forecast(String vin, int days) {
        if (days < 7 || days > MAX_DAYS) {
            throw new IllegalArgumentException("Der Zeitraum muss zwischen 7 und 365 Tagen liegen.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime windowStart = LocalDate.now(clock).minusDays(days - 1L).atStartOfDay();
        List<TeslaCharge> charges = vin != null
                ? chargeRepository.findByVinAndStartedAtGreaterThanEqualOrderByStartedAtDesc(vin, windowStart)
                : chargeRepository.findByStartedAtGreaterThanEqualOrderByStartedAtDesc(windowStart);
        List<TeslaDrive> drives = vin != null
                ? driveRepository.findByVinAndStartedAtGreaterThanEqualOrderByStartedAtDesc(vin, windowStart)
                : driveRepository.findByStartedAtGreaterThanEqualOrderByStartedAtDesc(windowStart);

        LocalDateTime dataSince = dataSince(vin);
        LocalDateTime basisStart = dataSince == null || dataSince.isBefore(windowStart) ? windowStart : dataSince;
        double basisDays = dataSince == null ? 0 : Math.max(0, Duration.between(basisStart, now).toMinutes() / 1440.0);

        TeslaCostSettingsService.Values prices = settingsService.current();
        MeterCostCalculator.PriceBook utility = prices.homePricePerKwh() == null
                ? meterCostCalculator.priceBookFor(MeterType.ELECTRICITY) : null;
        List<SuperchargerSite> sites = superchargerCatalog.sites();
        TeslaPlaceMatcher places = placeService.matcher();

        List<TeslaCostForecastCalculator.Session> sessions = charges.stream()
                .filter(c -> c.getEnergyAddedKwh() != null)
                .map(c -> {
                    TeslaCostForecastCalculator.Kind kind = TeslaCostForecastCalculator.classify(c.getAtHome(),
                            c.getFastCharger(), c.getLatitude(), c.getLongitude(), sites);
                    Double placePrice = places.at(c.getLatitude(), c.getLongitude())
                            .map(TeslaPlaceMatcher.Place::pricePerKwh).orElse(null);
                    return new TeslaCostForecastCalculator.Session(kind, !Boolean.TRUE.equals(c.getFastCharger()),
                            c.getEnergyAddedKwh(), placePrice != null ? placePrice
                                    : price(kind, prices, utility, c.getStartedAt().toLocalDate()));
                })
                .toList();
        double distance = drives.stream().map(TeslaDrive::getDistanceKm).filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue).sum();

        TeslaCostForecastCalculator.Result r = TeslaCostForecastCalculator.calculate(sessions,
                prices.acLossPercent(), basisDays, distance);
        Double homePriceNow = prices.homePricePerKwh() != null ? prices.homePricePerKwh()
                : utility.costOf(BigDecimal.ONE, LocalDate.now(clock)).map(BigDecimal::doubleValue).orElse(null);
        return new TeslaCostForecastResponse(days, Math.round(basisDays * 10) / 10.0, dataSince,
                r.sessions(), r.energyAddedKwh(), r.gridKwh(), r.cost(), r.priceMissing(),
                r.perMonth(), r.perYear(), r.perFiveYears(), Math.round(distance * 10) / 10.0, r.costPer100Km(),
                homePriceNow, prices.homePricePerKwh() != null ? "SETTING" : homePriceNow != null ? "UTILITY" : null,
                prices.superchargerPricePerKwh(), prices.otherPricePerKwh(), prices.acLossPercent(),
                r.buckets().stream().map(b -> new TeslaCostForecastResponse.Bucket(b.kind().name(), b.sessions(),
                        b.energyAddedKwh(), b.gridKwh(), b.cost(), b.priceMissing())).toList());
    }

    private static Double price(TeslaCostForecastCalculator.Kind kind, TeslaCostSettingsService.Values prices,
                                MeterCostCalculator.PriceBook utility, LocalDate date) {
        return switch (kind) {
            case HOME -> prices.homePricePerKwh() != null ? prices.homePricePerKwh()
                    : utility.costOf(BigDecimal.ONE, date).map(BigDecimal::doubleValue).orElse(null);
            case SUPERCHARGER -> prices.superchargerPricePerKwh();
            case OTHER -> prices.otherPricePerKwh();
        };
    }

    /** Earliest recorded charge or drive; the forecast basis cannot start before it. */
    private LocalDateTime dataSince(String vin) {
        Optional<TeslaCharge> charge = vin != null ? chargeRepository.findFirstByVinOrderByStartedAtAsc(vin)
                : chargeRepository.findFirstByOrderByStartedAtAsc();
        Optional<TeslaDrive> drive = vin != null ? driveRepository.findFirstByVinOrderByStartedAtAsc(vin)
                : driveRepository.findFirstByOrderByStartedAtAsc();
        return Stream.of(charge.map(TeslaCharge::getStartedAt), drive.map(TeslaDrive::getStartedAt))
                .flatMap(Optional::stream).min(LocalDateTime::compareTo).orElse(null);
    }
}
