package com.household.manager.tesla.cost;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The only rule of the charging cost statistics (pure functions): cost, energy and distance per week, month or
 * year, the places charged at most and the savings against a combustion car. Grid energy and AC loss follow
 * {@link TeslaCostForecastCalculator}. A period's combustion cost = Σ km driven × l/100 km × fuel price of the drive's
 * day (E10 average of that day, else the fallback price of {@link Fuel}); savings =
 * combustion cost − charging cost. Sessions without a price add energy but no cost and flag the period; the
 * savings of such a period are therefore too high, the flag says so.
 */
public final class TeslaChargingCostCalculator {

    public enum Group { WEEK, MONTH, YEAR }

    /**
     * One charge. {@code stationId} is the charging favorite, {@code placeId} the saved Tesla place (each
     * {@code null} without one); {@code placeName} is the favorite's name, else the place's name;
     * {@code chargerPowerKw} comes from the favorite; {@code pricePerKwh} is the resolved price, {@code null} =
     * unknown.
     */
    public record Charge(LocalDate day, TeslaCostForecastCalculator.Kind kind, String stationId, Long placeId,
                         String placeName, Double chargerPowerKw, boolean ac, double energyAddedKwh,
                         Double pricePerKwh) {
    }

    /** One drive; {@code fuelPricePerLiter} is the fuel price of its day, {@code null} = use {@link Fuel}. */
    public record Drive(LocalDate day, double distanceKm, Double fuelPricePerLiter) {

        public Drive(LocalDate day, double distanceKm) {
            this(day, distanceKm, null);
        }
    }

    /**
     * Fallback fuel price in €/l (for drives without a price of their own) and consumption in l/100 km of the
     * comparison car; without consumption there is no comparison.
     */
    public record Fuel(Double pricePerLiter, Double litersPer100Km) {

        /** Price for a drive, {@code null} = unknown. */
        Double priceFor(Drive drive) {
            return drive.fuelPricePerLiter() != null ? drive.fuelPricePerLiter() : pricePerLiter;
        }
    }

    /** Combustion cost of one drive, {@code null} without consumption or price. */
    public static Double combustionCost(Drive drive, Fuel fuel) {
        Double price = fuel.priceFor(drive);
        return fuel.litersPer100Km() == null || price == null ? null
                : drive.distanceKm() * fuel.litersPer100Km() / 100 * price;
    }

    public record Sum(int sessions, double energyAddedKwh, double gridKwh, double cost, boolean priceMissing,
                      double distanceKm, Double combustionCost, Double savings, Double pricePerKwh,
                      Double costPer100Km) {
    }

    public record Period(LocalDate start, Sum sum) {
    }

    /**
     * A place in the ranking: a charging favorite ({@code stationId}), else a saved Tesla place
     * ({@code placeId}), else the kind (HOME, SUPERCHARGER, OTHER, both ids {@code null}).
     * {@code sharePercent} is the share of all grid energy.
     */
    public record Place(String key, String stationId, Long placeId, String name, TeslaCostForecastCalculator.Kind kind,
                        Double chargerPowerKw, int sessions, double gridKwh, Double cost, boolean priceMissing,
                        Double pricePerKwh, double sharePercent) {
    }

    public record Result(List<Period> periods, Sum total, List<Place> places) {
    }

    /** Below this distance the cost per 100 km is not shown, it would be noise. */
    public static final double MIN_DISTANCE_FOR_PER_KM = TeslaCostForecastCalculator.MIN_DISTANCE_FOR_PER_KM;

    private TeslaChargingCostCalculator() {
    }

    public static LocalDate periodStart(LocalDate day, Group group) {
        return switch (group) {
            case WEEK -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MONTH -> day.withDayOfMonth(1);
            case YEAR -> day.withDayOfYear(1);
        };
    }

    /** Start of the oldest of {@code count} periods ending with the one that contains {@code today}. */
    public static LocalDate windowStart(LocalDate today, Group group, int count) {
        LocalDate current = periodStart(today, group);
        return switch (group) {
            case WEEK -> current.minusWeeks(count - 1L);
            case MONTH -> current.minusMonths(count - 1L);
            case YEAR -> current.minusYears(count - 1L);
        };
    }

    /**
     * Energy drawn from the grid or billed by the charger: the car reports what reached the battery, so both AC
     * and DC sessions add their charging loss.
     */
    public static double gridKwh(double energyAddedKwh, boolean ac, double acLossPercent, double dcLossPercent) {
        return energyAddedKwh * (1 + (ac ? acLossPercent : dcLossPercent) / 100);
    }

    public static Result calculate(List<Charge> charges, List<Drive> drives, Group group, LocalDate windowStart,
                                   LocalDate today, double acLossPercent, double dcLossPercent,
                                   Fuel fuel) {
        Map<LocalDate, Acc> periods = new LinkedHashMap<>();
        for (LocalDate p = periodStart(windowStart, group); !p.isAfter(today); p = next(p, group)) {
            periods.put(p, new Acc());
        }
        Acc total = new Acc();
        Map<String, PlaceAcc> places = new LinkedHashMap<>();

        for (Charge c : charges) {
            if (!(c.energyAddedKwh() > 0) || c.day().isBefore(windowStart) || c.day().isAfter(today)) {
                continue;
            }
            double grid = gridKwh(c.energyAddedKwh(), c.ac(), acLossPercent, dcLossPercent);
            Acc period = periods.get(periodStart(c.day(), group));
            period.addCharge(c, grid);
            total.addCharge(c, grid);
            String key = c.stationId() != null ? "station:" + c.stationId()
                    : c.placeId() != null ? "place:" + c.placeId() : c.kind().name();
            places.computeIfAbsent(key, k -> new PlaceAcc(k, c)).add(c, grid);
        }
        for (Drive d : drives) {
            if (!(d.distanceKm() > 0) || d.day().isBefore(windowStart) || d.day().isAfter(today)) {
                continue;
            }
            Double combustion = combustionCost(d, fuel);
            periods.get(periodStart(d.day(), group)).addDrive(d, combustion);
            total.addDrive(d, combustion);
        }

        List<Period> periodList = new ArrayList<>();
        periods.forEach((start, acc) -> periodList.add(new Period(start, acc.toSum(fuel))));
        double totalGrid = total.grid;
        List<Place> placeList = places.values().stream()
                .map(p -> p.toPlace(totalGrid))
                .sorted(Comparator.comparingDouble(Place::gridKwh).reversed().thenComparing(Place::name))
                .toList();
        return new Result(periodList, total.toSum(fuel), placeList);
    }

    private static LocalDate next(LocalDate start, Group group) {
        return switch (group) {
            case WEEK -> start.plusWeeks(1);
            case MONTH -> start.plusMonths(1);
            case YEAR -> start.plusYears(1);
        };
    }

    static String kindName(TeslaCostForecastCalculator.Kind kind) {
        return switch (kind) {
            case HOME -> "Zuhause";
            case SUPERCHARGER -> "Supercharger";
            case OTHER -> "Unterwegs (ohne Ort)";
        };
    }

    private static final class Acc {
        int sessions;
        double added;
        double grid;
        double pricedGrid;
        double cost;
        boolean missing;
        double distanceKm;
        double combustion;
        boolean combustionMissing;

        void addDrive(Drive d, Double combustionCost) {
            distanceKm += d.distanceKm();
            if (combustionCost == null) {
                combustionMissing = true;
            } else {
                combustion += combustionCost;
            }
        }

        void addCharge(Charge c, double gridKwh) {
            sessions++;
            added += c.energyAddedKwh();
            grid += gridKwh;
            if (c.pricePerKwh() == null) {
                missing = true;
            } else {
                pricedGrid += gridKwh;
                cost += gridKwh * c.pricePerKwh();
            }
        }

        Sum toSum(Fuel fuel) {
            boolean comparable = fuel.litersPer100Km() != null && !combustionMissing
                    && (distanceKm > 0 || fuel.pricePerLiter() != null);
            Double combustion = comparable ? round(this.combustion, 2) : null;
            double roundedCost = round(cost, 2);
            return new Sum(sessions, round(added, 1), round(grid, 1), roundedCost, missing, round(distanceKm, 1),
                    combustion, combustion == null ? null : round(combustion - roundedCost, 2),
                    pricedGrid > 0 ? round(cost / pricedGrid, 3) : null,
                    distanceKm >= MIN_DISTANCE_FOR_PER_KM && !missing ? round(cost / distanceKm * 100, 2) : null);
        }
    }

    private static final class PlaceAcc {
        final String key;
        final String stationId;
        final Long placeId;
        final String name;
        final TeslaCostForecastCalculator.Kind kind;
        final Double chargerPowerKw;
        int sessions;
        double grid;
        double pricedGrid;
        double cost;
        boolean missing;

        PlaceAcc(String key, Charge first) {
            this.key = key;
            this.stationId = first.stationId();
            this.placeId = first.stationId() != null ? null : first.placeId();
            this.name = first.stationId() != null || first.placeId() != null ? first.placeName()
                    : kindName(first.kind());
            this.kind = first.kind();
            this.chargerPowerKw = first.chargerPowerKw();
        }

        void add(Charge c, double gridKwh) {
            sessions++;
            grid += gridKwh;
            if (c.pricePerKwh() == null) {
                missing = true;
            } else {
                pricedGrid += gridKwh;
                cost += gridKwh * c.pricePerKwh();
            }
        }

        Place toPlace(double totalGrid) {
            return new Place(key, stationId, placeId, name, kind, chargerPowerKw, sessions, round(grid, 1),
                    pricedGrid > 0 ? round(cost, 2) : null, missing,
                    pricedGrid > 0 ? round(cost / pricedGrid, 3) : null,
                    totalGrid > 0 ? round(grid / totalGrid * 100, 1) : 0);
        }
    }

    private static double round(double value, int digits) {
        double f = Math.pow(10, digits);
        return Math.round(value * f) / f;
    }
}
