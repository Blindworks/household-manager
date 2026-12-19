package com.household.manager.tesla.cost;

import com.household.manager.charging.supercharger.SuperchargerSite;
import com.household.manager.tractive.GeoZone;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The only rule of the Tesla cost forecast (pure functions). A charging session is HOME when the car was at
 * home, SUPERCHARGER when it charged DC within {@link #SUPERCHARGER_RADIUS_METERS} of a known Supercharger
 * site, otherwise OTHER. Energy from the grid = energy added to the battery, plus the configured loss on AC
 * sessions (DC is billed at the charger). The forecast scales the cost of the basis window to a month
 * (365/12 days), a year and five years; with a price missing for a kind its cost is left out and flagged.
 */
public final class TeslaCostForecastCalculator {

    public static final double SUPERCHARGER_RADIUS_METERS = 250;
    public static final double DAYS_PER_MONTH = 365.0 / 12;
    /** Below this distance the cost per 100 km is not shown, it would be noise. */
    public static final double MIN_DISTANCE_FOR_PER_KM = 50;

    public enum Kind { HOME, SUPERCHARGER, OTHER }

    /** One session; {@code pricePerKwh} is the resolved price for its kind and date, {@code null} = unknown. */
    public record Session(Kind kind, boolean ac, double energyAddedKwh, Double pricePerKwh) {
    }

    public record Bucket(Kind kind, int sessions, double energyAddedKwh, double gridKwh, Double cost,
                         boolean priceMissing) {
    }

    public record Result(List<Bucket> buckets, int sessions, double energyAddedKwh, double gridKwh, double cost,
                         boolean priceMissing, Double perMonth, Double perYear, Double perFiveYears,
                         Double costPer100Km) {
    }

    /**
     * The comparison car over the same basis: what its fuel would have cost for the km driven in the window,
     * scaled like the charging cost, and the savings (combustion − charging, both scaled). {@code null} values =
     * no consumption or no fuel price, or no charging forecast for the savings.
     */
    public record Comparison(Double combustionCost, Double perMonth, Double perYear, Double perFiveYears,
                             Double savingsPerMonth, Double savingsPerYear, Double savingsPerFiveYears) {
    }

    private TeslaCostForecastCalculator() {
    }

    /** Combustion cost of the drives scaled to month, year and five years like {@link #calculate}. */
    public static Comparison compare(List<TeslaChargingCostCalculator.Drive> drives,
                                     TeslaChargingCostCalculator.Fuel fuel, double basisDays, Result charging) {
        double combustion = 0;
        for (TeslaChargingCostCalculator.Drive d : drives) {
            if (!(d.distanceKm() > 0)) {
                continue;
            }
            Double cost = TeslaChargingCostCalculator.combustionCost(d, fuel);
            if (cost == null) {
                return new Comparison(null, null, null, null, null, null, null);
            }
            combustion += cost;
        }
        if (fuel.litersPer100Km() == null || basisDays <= 0) {
            return new Comparison(null, null, null, null, null, null, null);
        }
        double perDay = combustion / Math.max(1, basisDays);
        double month = round(perDay * DAYS_PER_MONTH, 2);
        double year = round(perDay * 365, 0);
        double five = round(perDay * 365 * 5, 0);
        return new Comparison(round(combustion, 2), month, year, five,
                charging.perMonth() == null ? null : round(month - charging.perMonth(), 2),
                charging.perYear() == null ? null : round(year - charging.perYear(), 0),
                charging.perFiveYears() == null ? null : round(five - charging.perFiveYears(), 0));
    }

    public static Kind classify(Boolean atHome, Boolean fastCharger, Double latitude, Double longitude,
                                List<SuperchargerSite> sites) {
        if (Boolean.TRUE.equals(atHome)) {
            return Kind.HOME;
        }
        if (Boolean.TRUE.equals(fastCharger) && latitude != null && longitude != null && sites != null) {
            for (SuperchargerSite site : sites) {
                if (site.lat() != null && site.lon() != null
                        && GeoZone.distanceMeters(latitude, longitude, site.lat(), site.lon()) <= SUPERCHARGER_RADIUS_METERS) {
                    return Kind.SUPERCHARGER;
                }
            }
        }
        return Kind.OTHER;
    }

    /**
     * @param basisDays   days the window really covers (history may start later), at least 1
     * @param distanceKm  km driven in the same window
     */
    public static Result calculate(List<Session> sessions, double acLossPercent, double dcLossPercent,
                                   double basisDays, double distanceKm) {
        Map<Kind, double[]> sums = new EnumMap<>(Kind.class);
        Map<Kind, Integer> counts = new EnumMap<>(Kind.class);
        Map<Kind, Boolean> missing = new EnumMap<>(Kind.class);
        for (Session s : sessions) {
            if (!(s.energyAddedKwh() > 0)) {
                continue;
            }
            double grid = TeslaChargingCostCalculator.gridKwh(s.energyAddedKwh(), s.ac(), acLossPercent, dcLossPercent);
            double[] sum = sums.computeIfAbsent(s.kind(), k -> new double[4]);
            sum[0] += s.energyAddedKwh();
            sum[1] += grid;
            if (s.pricePerKwh() == null) {
                missing.put(s.kind(), true);
            } else {
                sum[2] += grid * s.pricePerKwh();
                sum[3]++;
            }
            counts.merge(s.kind(), 1, Integer::sum);
        }

        List<Bucket> buckets = new ArrayList<>();
        int total = 0;
        double added = 0;
        double grid = 0;
        double cost = 0;
        boolean anyMissing = false;
        for (Kind kind : Kind.values()) {
            double[] sum = sums.get(kind);
            if (sum == null) {
                continue;
            }
            boolean kindMissing = missing.getOrDefault(kind, false);
            boolean anyPriced = sum[3] > 0;
            buckets.add(new Bucket(kind, counts.get(kind), round(sum[0], 1), round(sum[1], 1),
                    anyPriced ? round(sum[2], 2) : null, kindMissing));
            total += counts.get(kind);
            added += sum[0];
            grid += sum[1];
            cost += sum[2];
            anyMissing |= kindMissing;
        }

        double days = Math.max(1, basisDays);
        double perDay = cost / days;
        Double per100 = distanceKm >= MIN_DISTANCE_FOR_PER_KM && !anyMissing ? round(cost / distanceKm * 100, 2) : null;
        boolean hasData = total > 0;
        return new Result(buckets, total, round(added, 1), round(grid, 1), round(cost, 2), anyMissing,
                hasData ? round(perDay * DAYS_PER_MONTH, 2) : null,
                hasData ? round(perDay * 365, 0) : null,
                hasData ? round(perDay * 365 * 5, 0) : null,
                per100);
    }

    private static double round(double value, int digits) {
        double f = Math.pow(10, digits);
        return Math.round(value * f) / f;
    }
}
