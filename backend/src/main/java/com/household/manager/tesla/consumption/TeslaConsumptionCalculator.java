package com.household.manager.tesla.consumption;

import com.household.manager.model.entity.TeslaDrive;
import com.household.manager.tesla.range.TeslaRealRangeCalculator;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * The only rule for the consumption statistics. Pure functions over recorded drives ({@code tesla_drive}),
 * no Tesla request.
 *
 * <ul>
 *   <li>Only drives that count for the real-world range ({@link TeslaRealRangeCalculator#counts}) get an
 *       energy value; all drives count for the distance.</li>
 *   <li>Energy of a drive: with a known rated range at 100 % ({@link Basis#RATED_RANGE}) it is
 *       rated range used / full rated range × capacity (fine-grained, the range has decimals); otherwise
 *       ({@link Basis#BATTERY}) capacity × battery % used (integer steps, so only from
 *       {@link #MIN_BATTERY_BASIS_KM} on). Without capacity there is no energy at all.</li>
 *   <li>Wh/km of a period or temperature band = energy / distance of the drives with energy, shown from
 *       {@link #MIN_RATED_BASIS_KM} (rated basis) on.</li>
 *   <li>Temperature bands are {@link #TEMPERATURE_BAND} °C wide by the outside temperature of the drive.</li>
 * </ul>
 */
public final class TeslaConsumptionCalculator {

    public static final double MIN_RATED_BASIS_KM = 10.0;
    public static final double MIN_BATTERY_BASIS_KM = TeslaRealRangeCalculator.MIN_CONSUMPTION_KM;
    public static final int TEMPERATURE_BAND = 5;

    public enum Group { DAY, WEEK, MONTH }

    public enum Basis { RATED_RANGE, BATTERY }

    /** @param whPerKm whole Wh/km, null below the minimum distance or without capacity */
    public record Period(LocalDate start, int drives, double distanceKm, Double energyKwh, Double whPerKm,
                         Double outsideTemp) {
    }

    /** @param fromC lower bound (inclusive), the band ends {@link #TEMPERATURE_BAND} °C higher */
    public record TemperatureBand(int fromC, int toC, int drives, double distanceKm, Double whPerKm) {
    }

    /**
     * @param basis   energy basis, null without capacity
     * @param drivesUsed drives with an energy value
     */
    public record Result(Basis basis, int drives, int drivesUsed, double distanceKm, Double energyKwh,
                         Double whPerKm, List<Period> periods, List<TemperatureBand> temperatures) {
    }

    private TeslaConsumptionCalculator() {
    }

    /**
     * @param drives         drives of the window, any order
     * @param ratedFullKm    rated range at 100 %, may be null
     * @param capacityKwh    usable capacity, may be null
     */
    public static Result calculate(List<TeslaDrive> drives, Group group, Double ratedFullKm, Double capacityKwh) {
        Basis basis = basis(ratedFullKm, capacityKwh);
        Sum total = new Sum();
        Map<LocalDate, Sum> periods = new TreeMap<>();
        Map<Integer, Sum> bands = new TreeMap<>();
        for (TeslaDrive d : drives) {
            Double energy = energyKwh(d, basis, ratedFullKm, capacityKwh);
            total.add(d, energy);
            periods.computeIfAbsent(periodStart(d.getStartedAt().toLocalDate(), group), k -> new Sum()).add(d, energy);
            if (d.getOutsideTemp() != null && Double.isFinite(d.getOutsideTemp())) {
                int from = (int) Math.floor(d.getOutsideTemp() / TEMPERATURE_BAND) * TEMPERATURE_BAND;
                bands.computeIfAbsent(from, k -> new Sum()).add(d, energy);
            }
        }
        double minKm = basis == Basis.BATTERY ? MIN_BATTERY_BASIS_KM : MIN_RATED_BASIS_KM;
        List<Period> periodList = list(periods, (e) -> new Period(e.getKey(), e.getValue().drives,
                round(e.getValue().distance, 10), round(e.getValue().energyOrNull(), 10),
                e.getValue().whPerKm(minKm), round(e.getValue().averageTemp(), 10)));
        List<TemperatureBand> bandList = list(bands, (e) -> new TemperatureBand(e.getKey(),
                e.getKey() + TEMPERATURE_BAND, e.getValue().drives, round(e.getValue().distance, 10),
                e.getValue().whPerKm(minKm)));
        return new Result(basis, total.drives, total.withEnergy, round(total.distance, 10),
                round(total.energyOrNull(), 10), total.whPerKm(minKm), periodList, bandList);
    }

    /** Basis for the given values: rated range when the full range is known, else battery %, null without capacity. */
    public static Basis basis(Double ratedFullKm, Double capacityKwh) {
        return capacityKwh == null || capacityKwh <= 0 ? null
                : ratedFullKm != null && ratedFullKm > 0 ? Basis.RATED_RANGE : Basis.BATTERY;
    }

    /** Energy of one drive in kWh, null if it does not count or the basis lacks a value. */
    public static Double energyKwh(TeslaDrive d, Basis basis, Double ratedFullKm, Double capacityKwh) {
        if (basis == null || !TeslaRealRangeCalculator.counts(d)) {
            return null;
        }
        if (basis == Basis.RATED_RANGE) {
            return (d.getStartRangeKm() - d.getEndRangeKm()) / ratedFullKm * capacityKwh;
        }
        if (d.getStartBattery() == null || d.getEndBattery() == null || d.getStartBattery() < d.getEndBattery()) {
            return null;
        }
        return capacityKwh * (d.getStartBattery() - d.getEndBattery()) / 100.0;
    }

    /** First day of the period: the day, the Monday of the ISO week, or the first of the month. */
    static LocalDate periodStart(LocalDate day, Group group) {
        return switch (group) {
            case DAY -> day;
            case WEEK -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MONTH -> day.withDayOfMonth(1);
        };
    }

    private static <K, T> List<T> list(Map<K, Sum> map, Function<Map.Entry<K, Sum>, T> mapper) {
        List<T> out = new ArrayList<>();
        map.entrySet().forEach(e -> out.add(mapper.apply(e)));
        return out;
    }

    private static Double round(Double value, int factor) {
        return value == null ? null : Math.round(value * factor) / (double) factor;
    }

    private static final class Sum {
        int drives;
        int withEnergy;
        double distance;
        double energyDistance;
        double energy;
        double tempSum;
        int temps;

        void add(TeslaDrive d, Double energyKwh) {
            drives++;
            distance += d.getDistanceKm() == null ? 0 : d.getDistanceKm();
            if (energyKwh != null) {
                withEnergy++;
                energy += energyKwh;
                energyDistance += d.getDistanceKm();
            }
            if (d.getOutsideTemp() != null && Double.isFinite(d.getOutsideTemp())) {
                tempSum += d.getOutsideTemp();
                temps++;
            }
        }

        Double energyOrNull() {
            return withEnergy == 0 ? null : energy;
        }

        Double whPerKm(double minKm) {
            return withEnergy == 0 || energyDistance < minKm ? null : (double) Math.round(energy * 1000 / energyDistance);
        }

        Double averageTemp() {
            return temps == 0 ? null : tempSum / temps;
        }
    }
}
