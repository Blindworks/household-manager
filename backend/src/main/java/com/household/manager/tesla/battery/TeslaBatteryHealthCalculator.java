package com.household.manager.tesla.battery;

import com.household.manager.model.entity.TeslaCharge;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * The only rule for battery health. Pure functions over recorded charging sessions
 * ({@code tesla_charge}), no Tesla request.
 *
 * <ul>
 *   <li><b>Usable capacity</b> of one session = energy added / (battery % added / 100). Only sessions
 *       with at least {@link #MIN_ENERGY_KWH} and {@link #MIN_BATTERY_ADDED} points count, otherwise the
 *       integer battery level makes the result too coarse. Results outside
 *       {@link #MIN_CAPACITY_KWH}–{@link #MAX_CAPACITY_KWH} are dropped.</li>
 *   <li><b>Max range</b> of one session = rated range at the end / battery % at the end × 100. Only
 *       sessions with at least {@link #MIN_ENERGY_KWH} that ended at or above {@link #MIN_END_BATTERY} %.</li>
 *   <li><b>Current value</b> = median of the last {@link #RECENT_SAMPLES} samples of each kind
 *       (one odd session does not move it).</li>
 *   <li><b>Health</b> = current max range / original max range; without an original range,
 *       current capacity / original capacity; without either, unknown.</li>
 *   <li><b>Cycles</b> = all energy added / reference capacity (original, else the current estimate).
 *       Counts only what was recorded since the deploy.</li>
 * </ul>
 * {@code charge_energy_added} is the energy the car reports as added to the pack, so the capacity is
 * an estimate (heating/cooling during charging and cold packs push it down).
 */
public final class TeslaBatteryHealthCalculator {

    public static final double MIN_ENERGY_KWH = 5.0;
    public static final int MIN_BATTERY_ADDED = 20;
    public static final int MIN_END_BATTERY = 50;
    public static final double MIN_CAPACITY_KWH = 20;
    public static final double MAX_CAPACITY_KWH = 200;
    public static final int RECENT_SAMPLES = 10;

    private TeslaBatteryHealthCalculator() {
    }

    /** One session's estimate; either value may be null. */
    public record Sample(LocalDateTime at, Double odometerKm, Double capacityKwh, Double maxRangeKm) {
    }

    /**
     * @param sessions       charging sessions, oldest first
     * @param capacityKwh    current usable capacity (median of recent samples), null without samples
     * @param maxRangeKm     current max range at 100 % (median), null without samples
     * @param healthPercent  100 = as new, null without an original value or current value
     * @param basis          {@code RANGE} or {@code CAPACITY} — what the health is based on, null if unknown
     * @param cycles         equivalent full cycles since recording started, null without a reference capacity
     */
    public record Result(int sessions, double energyChargedKwh, Double capacityKwh, Double maxRangeKm,
                         Double healthPercent, String basis, Double cycles, List<Sample> samples) {
    }

    public static Result calculate(List<TeslaCharge> sessions, Double originalCapacityKwh, Double originalMaxRangeKm) {
        List<Sample> samples = new ArrayList<>();
        double energy = 0;
        for (TeslaCharge c : sessions) {
            if (c.getEnergyAddedKwh() != null && c.getEnergyAddedKwh() > 0) {
                energy += c.getEnergyAddedKwh();
            }
            Sample sample = sample(c);
            if (sample != null) {
                samples.add(sample);
            }
        }
        Double capacity = recentMedian(samples.stream().map(Sample::capacityKwh).toList());
        Double maxRange = recentMedian(samples.stream().map(Sample::maxRangeKm).toList());

        Double health = null;
        String basis = null;
        if (originalMaxRangeKm != null && maxRange != null) {
            health = round(maxRange / originalMaxRangeKm * 100, 10);
            basis = "RANGE";
        } else if (originalCapacityKwh != null && capacity != null) {
            health = round(capacity / originalCapacityKwh * 100, 10);
            basis = "CAPACITY";
        }
        Double reference = originalCapacityKwh != null ? originalCapacityKwh : capacity;
        Double cycles = reference != null && reference > 0 ? round(energy / reference, 10) : null;
        return new Result(sessions.size(), round(energy, 10), round(capacity, 10), round(maxRange, 1),
                health, basis, cycles, samples);
    }

    static Sample sample(TeslaCharge c) {
        Double energy = c.getEnergyAddedKwh();
        if (energy == null || energy < MIN_ENERGY_KWH) {
            return null;
        }
        Double capacity = null;
        if (c.getStartBattery() != null && c.getEndBattery() != null) {
            int added = c.getEndBattery() - c.getStartBattery();
            if (added >= MIN_BATTERY_ADDED) {
                double value = energy / (added / 100.0);
                if (value >= MIN_CAPACITY_KWH && value <= MAX_CAPACITY_KWH) {
                    capacity = round(value, 10);
                }
            }
        }
        Double maxRange = null;
        if (c.getEndBattery() != null && c.getEndBattery() >= MIN_END_BATTERY && c.getEndRangeKm() != null
                && c.getEndRangeKm() > 0) {
            maxRange = round(c.getEndRangeKm() * 100.0 / c.getEndBattery(), 1);
        }
        if (capacity == null && maxRange == null) {
            return null;
        }
        return new Sample(c.getEndedAt(), c.getOdometerKm(), capacity, maxRange);
    }

    /** Median of the last {@link #RECENT_SAMPLES} non-null values, null if there are none. */
    static Double recentMedian(List<Double> values) {
        List<Double> present = values.stream().filter(v -> v != null).toList();
        if (present.isEmpty()) {
            return null;
        }
        List<Double> recent = new ArrayList<>(present.subList(Math.max(0, present.size() - RECENT_SAMPLES), present.size()));
        recent.sort(Double::compare);
        int n = recent.size();
        return n % 2 == 1 ? recent.get(n / 2) : (recent.get(n / 2 - 1) + recent.get(n / 2)) / 2;
    }

    private static Double round(Double value, int factor) {
        return value == null ? null : Math.round(value * factor) / (double) factor;
    }
}
