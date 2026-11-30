package com.household.manager.tesla.range;

import com.household.manager.model.entity.TeslaDrive;

import java.util.ArrayList;
import java.util.List;

/**
 * The only rule for the real-world range. Pure functions over recorded drives ({@code tesla_drive}),
 * no Tesla request.
 *
 * <ul>
 *   <li>A drive counts when it covered at least {@link #MIN_DRIVE_KM}, both rated ranges are known, the
 *       rated range went down, and distance / rated range used lies within
 *       {@link #MIN_RATIO}–{@link #MAX_RATIO} (an unseen charge or a stale range otherwise distorts it).</li>
 *   <li>Basis: all counted drives, or the newest ones until their distance reaches {@code basisKm}.</li>
 *   <li><b>Efficiency</b> = distance driven / rated range used, summed over the basis (long drives weigh
 *       more). Unknown below {@link #MIN_TOTAL_KM}.</li>
 *   <li><b>Real range</b> = rated range × efficiency (now and at 100 %).</li>
 *   <li><b>Consumption</b> = capacity × battery % used / distance, only for drives with both battery
 *       levels and only from {@link #MIN_CONSUMPTION_KM} on (the battery level is an integer).</li>
 * </ul>
 */
public final class TeslaRealRangeCalculator {

    public static final double MIN_DRIVE_KM = 1.0;
    public static final double MIN_RATIO = 0.3;
    public static final double MAX_RATIO = 2.0;
    public static final double MIN_TOTAL_KM = 20.0;
    public static final double MIN_CONSUMPTION_KM = 50.0;
    /** Below this battery level the max range is not extrapolated from the current range. */
    public static final int MIN_BATTERY_FOR_EXTRAPOLATION = 20;

    private TeslaRealRangeCalculator() {
    }

    /**
     * @param drivesUsed         drives in the basis
     * @param distanceKm         distance of these drives
     * @param efficiencyPercent  100 = the car drives as far as the rated range says, null below the minimum
     * @param realRangeKm        current rated range × efficiency, null if either is unknown
     * @param ratedFullRangeKm   rated range at 100 % (battery health, else extrapolated), null if unknown
     * @param realFullRangeKm    rated full range × efficiency
     * @param consumptionWhPerKm whole Wh/km, null without capacity or below the minimum distance
     */
    public record Result(int drivesUsed, double distanceKm, Double efficiencyPercent, Double realRangeKm,
                         Double ratedFullRangeKm, Double realFullRangeKm, Double consumptionWhPerKm) {
    }

    /**
     * @param drives        recorded drives, oldest first
     * @param basisKm       newest drives up to this distance, null = all
     * @param ratedRangeKm  current rated range of the car, may be null
     * @param batteryLevel  current battery %, may be null
     * @param maxRangeKm    rated range at 100 % from battery health, may be null
     * @param capacityKwh   usable capacity (estimate or original), may be null
     */
    public static Result calculate(List<TeslaDrive> drives, Double basisKm, Double ratedRangeKm, Integer batteryLevel,
                                   Double maxRangeKm, Double capacityKwh) {
        List<TeslaDrive> basis = basis(drives, basisKm);
        double distance = 0;
        double rangeUsed = 0;
        double batteryDistance = 0;
        double batteryUsed = 0;
        for (TeslaDrive d : basis) {
            distance += d.getDistanceKm();
            rangeUsed += d.getStartRangeKm() - d.getEndRangeKm();
            if (d.getStartBattery() != null && d.getEndBattery() != null && d.getStartBattery() >= d.getEndBattery()) {
                batteryDistance += d.getDistanceKm();
                batteryUsed += d.getStartBattery() - d.getEndBattery();
            }
        }
        Double ratio = distance >= MIN_TOTAL_KM && rangeUsed > 0 ? distance / rangeUsed : null;

        Double ratedFull = ratedFullRange(maxRangeKm, ratedRangeKm, batteryLevel);
        Double consumption = null;
        if (capacityKwh != null && capacityKwh > 0 && batteryDistance >= MIN_CONSUMPTION_KM && batteryUsed > 0) {
            consumption = capacityKwh * batteryUsed / 100.0 * 1000 / batteryDistance;
        }
        return new Result(basis.size(), round(distance, 10), ratio == null ? null : round(ratio * 100, 10),
                times(ratedRangeKm, ratio), round(ratedFull, 1), times(ratedFull, ratio), round(consumption, 1));
    }

    /**
     * Rated range at 100 %: the battery-health max range, else extrapolated from the current range at
     * {@link #MIN_BATTERY_FOR_EXTRAPOLATION} % or more, else null.
     */
    public static Double ratedFullRange(Double maxRangeKm, Double ratedRangeKm, Integer batteryLevel) {
        if (maxRangeKm != null) {
            return maxRangeKm;
        }
        if (ratedRangeKm != null && batteryLevel != null && batteryLevel >= MIN_BATTERY_FOR_EXTRAPOLATION) {
            return ratedRangeKm * 100.0 / batteryLevel;
        }
        return null;
    }

    /** Counted drives of the basis, oldest first. */
    static List<TeslaDrive> basis(List<TeslaDrive> drives, Double basisKm) {
        List<TeslaDrive> counted = drives.stream().filter(TeslaRealRangeCalculator::counts).toList();
        if (basisKm == null) {
            return counted;
        }
        List<TeslaDrive> picked = new ArrayList<>();
        double sum = 0;
        for (int i = counted.size() - 1; i >= 0 && sum < basisKm; i--) {
            picked.add(0, counted.get(i));
            sum += counted.get(i).getDistanceKm();
        }
        return picked;
    }

    /** A drive with plausible distance and rated range used (the only filter, also for consumption). */
    public static boolean counts(TeslaDrive d) {
        if (d.getDistanceKm() == null || d.getDistanceKm() < MIN_DRIVE_KM
                || d.getStartRangeKm() == null || d.getEndRangeKm() == null) {
            return false;
        }
        double used = d.getStartRangeKm() - d.getEndRangeKm();
        if (used <= 0) {
            return false;
        }
        double ratio = d.getDistanceKm() / used;
        return ratio >= MIN_RATIO && ratio <= MAX_RATIO;
    }

    private static Double times(Double value, Double ratio) {
        return value == null || ratio == null ? null : round(value * ratio, 1);
    }

    private static Double round(Double value, int factor) {
        return value == null ? null : Math.round(value * factor) / (double) factor;
    }
}
