package com.household.manager.tesla.cost;

import com.household.manager.model.entity.TeslaCharge;
import com.household.manager.model.entity.TeslaDrive;
import com.household.manager.repository.TeslaChargeRepository;
import com.household.manager.repository.TeslaDriveRepository;
import com.household.manager.tesla.dto.TeslaCostForecastResponse;
import com.household.manager.tesla.fuel.FuelPriceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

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
 * request. The rule lives in {@link TeslaCostForecastCalculator}, the price of a session in
 * {@link TeslaChargePricing}.
 */
@Service
@RequiredArgsConstructor
public class TeslaCostForecastService {

    public static final int DEFAULT_DAYS = 30;
    public static final int MAX_DAYS = 365;

    private final TeslaChargeRepository chargeRepository;
    private final TeslaDriveRepository driveRepository;
    private final TeslaChargePricing pricing;
    private final FuelPriceService fuelPrices;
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

        TeslaChargePricing.Pricer pricer = pricing.pricer();
        TeslaCostSettingsService.Values prices = pricer.prices();
        List<TeslaCostForecastCalculator.Session> sessions = charges.stream()
                .filter(c -> c.getEnergyAddedKwh() != null)
                .map(pricer::price)
                .map(p -> new TeslaCostForecastCalculator.Session(p.kind(),
                        !Boolean.TRUE.equals(p.charge().getFastCharger()), p.charge().getEnergyAddedKwh(),
                        p.pricePerKwh()))
                .toList();
        double distance = drives.stream().map(TeslaDrive::getDistanceKm).filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue).sum();

        TeslaCostForecastCalculator.Result r = TeslaCostForecastCalculator.calculate(sessions,
                prices.acLossPercent(), prices.dcLossPercent(), basisDays, distance);
        FuelPriceService.Comparison fuel = fuelPrices.comparison(windowStart.toLocalDate(), LocalDate.now(clock));
        List<TeslaChargingCostCalculator.Drive> fuelDrives = drives.stream()
                .filter(d -> d.getDistanceKm() != null && d.getStartedAt() != null)
                .map(d -> new TeslaChargingCostCalculator.Drive(d.getStartedAt().toLocalDate(), d.getDistanceKm(),
                        fuel.priceOn(d.getStartedAt().toLocalDate())))
                .toList();
        TeslaCostForecastCalculator.Comparison c = TeslaCostForecastCalculator.compare(fuelDrives,
                new TeslaChargingCostCalculator.Fuel(fuel.pricePerLiter(), fuel.litersPer100Km()), basisDays, r);
        Double homePriceNow = pricer.homePriceNow(LocalDate.now(clock));
        return new TeslaCostForecastResponse(days, Math.round(basisDays * 10) / 10.0, dataSince,
                r.sessions(), r.energyAddedKwh(), r.gridKwh(), r.cost(), r.priceMissing(),
                r.perMonth(), r.perYear(), r.perFiveYears(), Math.round(distance * 10) / 10.0, r.costPer100Km(),
                homePriceNow, prices.homePricePerKwh() != null ? "SETTING" : homePriceNow != null ? "UTILITY" : null,
                prices.superchargerPricePerKwh(), prices.otherPricePerKwh(), prices.acLossPercent(),
                prices.dcLossPercent(),
                new TeslaCostForecastResponse.Comparison(fuel.carName(), fuel.litersPer100Km(), fuel.consumptionDefault(),
                        fuel.pricePerLiter(), fuel.source() == null ? null : fuel.source().name(), fuel.priceAt(),
                        fuel.stations(), c.combustionCost(), c.perMonth(), c.perYear(), c.perFiveYears(),
                        c.savingsPerMonth(), c.savingsPerYear(), c.savingsPerFiveYears()),
                r.buckets().stream().map(b -> new TeslaCostForecastResponse.Bucket(b.kind().name(), b.sessions(),
                        b.energyAddedKwh(), b.gridKwh(), b.cost(), b.priceMissing())).toList());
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
