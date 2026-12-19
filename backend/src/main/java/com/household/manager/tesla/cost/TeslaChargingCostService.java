package com.household.manager.tesla.cost;

import com.household.manager.model.entity.TeslaCharge;
import com.household.manager.model.entity.TeslaDrive;
import com.household.manager.repository.TeslaChargeRepository;
import com.household.manager.repository.TeslaDriveRepository;
import com.household.manager.tesla.dto.TeslaChargingCostsResponse;
import com.household.manager.tesla.fuel.FuelPriceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Charging cost statistics of the Tesla (page /tesla): cost per week, month or year, where the car charges most
 * and the savings against the comparison car (fuel price of each drive's day from {@link FuelPriceService}). Derived on read from the recorded charges and drives, no own table,
 * no Tesla request. Prices come from {@link TeslaChargePricing}, the rule from {@link TeslaChargingCostCalculator}.
 */
@Service
@RequiredArgsConstructor
public class TeslaChargingCostService {

    public static final int MAX_PERIODS = 60;

    private final TeslaChargeRepository chargeRepository;
    private final TeslaDriveRepository driveRepository;
    private final TeslaChargePricing pricing;
    private final FuelPriceService fuelPrices;
    private final Clock clock;

    public static int defaultPeriods(TeslaChargingCostCalculator.Group group) {
        return group == TeslaChargingCostCalculator.Group.YEAR ? 5 : 12;
    }

    public static TeslaChargingCostCalculator.Group parseGroup(String raw) {
        try {
            return TeslaChargingCostCalculator.Group.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("Unbekannte Gruppierung: " + raw + " (WEEK, MONTH oder YEAR).");
        }
    }

    public TeslaChargingCostsResponse costs(String vin, TeslaChargingCostCalculator.Group group, int periods) {
        if (periods < 1 || periods > MAX_PERIODS) {
            throw new IllegalArgumentException("Es sind 1 bis " + MAX_PERIODS + " Zeiträume möglich.");
        }
        LocalDate today = LocalDate.now(clock);
        LocalDate windowStart = TeslaChargingCostCalculator.windowStart(today, group, periods);
        LocalDateTime from = windowStart.atStartOfDay();
        List<TeslaCharge> charges = vin != null
                ? chargeRepository.findByVinAndStartedAtGreaterThanEqualOrderByStartedAtDesc(vin, from)
                : chargeRepository.findByStartedAtGreaterThanEqualOrderByStartedAtDesc(from);
        List<TeslaDrive> drives = vin != null
                ? driveRepository.findByVinAndStartedAtGreaterThanEqualOrderByStartedAtDesc(vin, from)
                : driveRepository.findByStartedAtGreaterThanEqualOrderByStartedAtDesc(from);

        TeslaChargePricing.Pricer pricer = pricing.pricer();
        TeslaCostSettingsService.Values prices = pricer.prices();
        List<TeslaChargingCostCalculator.Charge> sessions = charges.stream()
                .filter(c -> c.getEnergyAddedKwh() != null)
                .map(pricer::price)
                .map(p -> new TeslaChargingCostCalculator.Charge(p.charge().getStartedAt().toLocalDate(), p.kind(),
                        p.favorite() == null ? null : p.favorite().stationId(),
                        p.place() == null ? null : p.place().id(),
                        p.favorite() != null ? p.favorite().label() : p.place() == null ? null : p.place().name(),
                        p.favorite() == null ? null : p.favorite().chargerPowerKw(),
                        !Boolean.TRUE.equals(p.charge().getFastCharger()), p.charge().getEnergyAddedKwh(),
                        p.pricePerKwh()))
                .toList();
        FuelPriceService.Comparison comparison = fuelPrices.comparison(windowStart, today);
        List<TeslaChargingCostCalculator.Drive> driveList = drives.stream()
                .filter(d -> d.getDistanceKm() != null)
                .map(d -> new TeslaChargingCostCalculator.Drive(d.getStartedAt().toLocalDate(), d.getDistanceKm(),
                        comparison.priceOn(d.getStartedAt().toLocalDate())))
                .toList();
        TeslaChargingCostCalculator.Fuel fuel = new TeslaChargingCostCalculator.Fuel(comparison.pricePerLiter(),
                comparison.litersPer100Km());

        TeslaChargingCostCalculator.Result r = TeslaChargingCostCalculator.calculate(sessions, driveList, group,
                windowStart, today, prices.acLossPercent(), prices.dcLossPercent(), fuel);
        return new TeslaChargingCostsResponse(group.name(), windowStart, dataSince(vin),
                comparison.carName(), comparison.pricePerLiter(), comparison.litersPer100Km(),
                comparison.consumptionDefault(), comparison.source() == null ? null : comparison.source().name(),
                comparison.priceAt(), comparison.stations(), prices.acLossPercent(),
                prices.dcLossPercent(),
                toDto(r.total()),
                r.periods().stream().map(p -> new TeslaChargingCostsResponse.Period(p.start(), toDto(p.sum()))).toList(),
                r.places().stream().map(p -> new TeslaChargingCostsResponse.Place(p.key(), p.stationId(), p.placeId(), p.name(),
                        p.kind().name(), p.chargerPowerKw(), p.sessions(), p.gridKwh(), p.cost(), p.priceMissing(),
                        p.pricePerKwh(), p.sharePercent())).toList());
    }

    private static TeslaChargingCostsResponse.Sum toDto(TeslaChargingCostCalculator.Sum s) {
        return new TeslaChargingCostsResponse.Sum(s.sessions(), s.energyAddedKwh(), s.gridKwh(), s.cost(),
                s.priceMissing(), s.distanceKm(), s.combustionCost(), s.savings(), s.pricePerKwh(), s.costPer100Km());
    }

    /** Earliest recorded charge or drive; the statistics cannot know anything before it. */
    private LocalDateTime dataSince(String vin) {
        Optional<TeslaCharge> charge = vin != null ? chargeRepository.findFirstByVinOrderByStartedAtAsc(vin)
                : chargeRepository.findFirstByOrderByStartedAtAsc();
        Optional<TeslaDrive> drive = vin != null ? driveRepository.findFirstByVinOrderByStartedAtAsc(vin)
                : driveRepository.findFirstByOrderByStartedAtAsc();
        return Stream.of(charge.map(TeslaCharge::getStartedAt), drive.map(TeslaDrive::getStartedAt))
                .flatMap(Optional::stream).filter(Objects::nonNull).min(LocalDateTime::compareTo).orElse(null);
    }
}
