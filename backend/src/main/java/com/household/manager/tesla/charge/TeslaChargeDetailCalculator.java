package com.household.manager.tesla.charge;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The only rule for the derived values of one charging session (pure). Input are the reads of the car during
 * the session; every value that the reads cannot back stays {@code null}, never guessed.
 */
final class TeslaChargeDetailCalculator {

    /** Two reads further apart than this are not integrated (the power in between is unknown). */
    static final Duration MAX_GAP = Duration.ofMinutes(20);
    /** Below this much input energy the efficiency is too coarse to show. */
    static final double MIN_INPUT_KWH = 1.0;
    /** Efficiencies outside this band come from bad reads (rounded kW, counter resets), not from the charger. */
    static final double MIN_EFFICIENCY = 60;
    static final double MAX_EFFICIENCY = 100;

    private TeslaChargeDetailCalculator() {
    }

    /** One read during the session; {@code charging} = the car reported Charging/Starting. */
    record Read(LocalDateTime at, boolean charging, Integer batteryLevel, Double powerKw, Double energyAddedKwh,
                Double rangeKm, Integer voltage, Integer current, Integer reportedPhases) {
    }

    record Result(Double measuredInputKwh, Double efficiencyPercent, Integer averageVoltage, Integer averageCurrent,
                  Integer phases) {
    }

    static Double averagePowerKw(Double energyAddedKwh, long minutes) {
        if (energyAddedKwh == null || energyAddedKwh <= 0 || minutes < 10) {
            return null;
        }
        return round(energyAddedKwh * 60 / minutes, 10);
    }

    static Double rangePerHourKm(Double rangeAddedKm, long minutes) {
        if (rangeAddedKm == null || rangeAddedKm <= 0 || minutes < 10) {
            return null;
        }
        return (double) Math.round(rangeAddedKm * 60 / minutes);
    }

    /** Input energy, efficiency, voltage, current and phases; only for AC sessions ({@code fastCharger} not true). */
    static Result ac(List<Read> reads, Boolean fastCharger) {
        if (Boolean.TRUE.equals(fastCharger)) {
            return new Result(null, null, null, null, null);
        }
        double input = 0;
        double added = 0;
        boolean addedKnown = true;
        for (int i = 1; i < reads.size(); i++) {
            Read a = reads.get(i - 1);
            Read b = reads.get(i);
            Double pa = inputKw(a);
            Double pb = inputKw(b);
            if (!a.charging() || !b.charging() || pa == null || pb == null) {
                continue;
            }
            Duration gap = Duration.between(a.at(), b.at());
            if (gap.isNegative() || gap.isZero() || gap.compareTo(MAX_GAP) > 0) {
                continue;
            }
            input += (pa + pb) / 2 * gap.toSeconds() / 3600.0;
            if (a.energyAddedKwh() == null || b.energyAddedKwh() == null || b.energyAddedKwh() < a.energyAddedKwh()) {
                addedKnown = false;
            } else {
                added += b.energyAddedKwh() - a.energyAddedKwh();
            }
        }
        Double inputKwh = input > 0 ? round(input, 100) : null;
        Double efficiency = null;
        if (addedKnown && input >= MIN_INPUT_KWH) {
            double percent = Math.round(added / input * 100);
            efficiency = percent >= MIN_EFFICIENCY && percent <= MAX_EFFICIENCY ? percent : null;
        }
        return new Result(inputKwh, efficiency, average(reads, Read::voltage), average(reads, Read::current),
                mostCommonPhases(reads));
    }

    /**
     * Power taken from the charger. Voltage × current × phases is finer than the whole kW the car reports;
     * the phases are derived from the reported power because some cars report 2 phases on a three-phase charge.
     */
    static Double inputKw(Read r) {
        Integer phases = phases(r);
        if (phases != null && r.voltage() != null && r.current() != null) {
            return r.voltage() * r.current() * phases / 1000.0;
        }
        return r.powerKw() != null && r.powerKw() > 0 ? r.powerKw() : null;
    }

    static Integer phases(Read r) {
        if (r.voltage() == null || r.current() == null || r.voltage() < 100 || r.current() <= 0) {
            return null;
        }
        if (r.powerKw() != null && r.powerKw() > 0) {
            long derived = Math.round(r.powerKw() * 1000 / (r.voltage() * (double) r.current()));
            if (derived >= 1 && derived <= 3) {
                return (int) derived;
            }
        }
        Integer reported = r.reportedPhases();
        return reported != null && reported >= 1 && reported <= 3 ? reported : null;
    }

    private static Integer mostCommonPhases(List<Read> reads) {
        Map<Integer, Integer> counts = new HashMap<>();
        for (Read r : reads) {
            Integer p = r.charging() ? phases(r) : null;
            if (p != null) {
                counts.merge(p, 1, Integer::sum);
            }
        }
        return counts.entrySet().stream()
                .max(Map.Entry.<Integer, Integer>comparingByValue().thenComparing(Map.Entry.comparingByKey()))
                .map(Map.Entry::getKey).orElse(null);
    }

    private static Integer average(List<Read> reads, java.util.function.Function<Read, Integer> value) {
        List<Integer> values = new ArrayList<>();
        for (Read r : reads) {
            Integer v = value.apply(r);
            if (r.charging() && v != null && v > 0) {
                values.add(v);
            }
        }
        return values.isEmpty() ? null
                : (int) Math.round(values.stream().mapToInt(Integer::intValue).average().orElse(0));
    }

    private static double round(double value, int factor) {
        return Math.round(value * factor) / (double) factor;
    }
}
