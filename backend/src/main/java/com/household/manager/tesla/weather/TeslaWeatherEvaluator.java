package com.household.manager.tesla.weather;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Only rule set of the weather at the car (pure functions). "Current" is the newest hour that has started.
 * <ul>
 *   <li>Wet: at least {@link #WET_MM} mm in the hour, or a rain/sleet/snow/hail/thunderstorm condition.</li>
 *   <li>Frost: the current hour or one of the next {@link #FROST_AHEAD} at or below the frost threshold.</li>
 *   <li>Rain: the current hour is wet; "expected" is the first wet hour within {@link #RAIN_AHEAD}.</li>
 * </ul>
 * Missing values never count as frost or rain.
 */
public final class TeslaWeatherEvaluator {

    public static final double WET_MM = 0.1;
    public static final Duration FROST_AHEAD = Duration.ofHours(3);
    public static final Duration RAIN_AHEAD = Duration.ofHours(3);
    public static final Duration OUTLOOK = Duration.ofHours(12);
    public static final int FORECAST_HOURS = 24;
    public static final int FORECAST_DAYS = 2;

    private static final Set<String> WET_CONDITIONS = Set.of("rain", "sleet", "snow", "hail", "thunderstorm");

    public record Assessment(
            TeslaWeatherHour current,
            boolean frost,
            boolean rain,
            Instant frostExpectedAt,
            Instant rainExpectedAt,
            Double minTemperatureNext12h) {
    }

    public record Day(LocalDate date, Double temperatureMin, Double temperatureMax, Double precipitation,
                      String icon) {
    }

    private TeslaWeatherEvaluator() {
    }

    /** {@code null} when there is no hour at all. */
    public static Assessment assess(List<TeslaWeatherHour> hours, Instant now, double frostThresholdC) {
        int index = currentIndex(hours, now);
        if (index < 0) {
            return null;
        }
        TeslaWeatherHour current = hours.get(index);
        List<TeslaWeatherHour> ahead = hours.subList(index, hours.size());

        Instant frostAt = firstWithin(ahead, now.plus(OUTLOOK), h -> isFrost(h, frostThresholdC));
        boolean frost = frostAt != null && !frostAt.isAfter(now.plus(FROST_AHEAD));
        boolean rain = isWet(current);
        Instant rainAt = rain ? null : firstWithin(ahead, now.plus(RAIN_AHEAD), TeslaWeatherEvaluator::isWet);
        Double min = ahead.stream()
                .filter(h -> !h.time().isAfter(now.plus(OUTLOOK)) && h.temperature() != null)
                .map(TeslaWeatherHour::temperature)
                .min(Double::compare).orElse(null);
        return new Assessment(current, frost, rain, frostAt, rainAt, min);
    }

    /** The current hour and up to {@link #FORECAST_HOURS} - 1 following ones. */
    public static List<TeslaWeatherHour> upcoming(List<TeslaWeatherHour> hours, Instant now) {
        int index = currentIndex(hours, now);
        if (index < 0) {
            return List.of();
        }
        return List.copyOf(hours.subList(index, Math.min(hours.size(), index + FORECAST_HOURS)));
    }

    /** Today and tomorrow (local dates); a day without temperatures is left out. */
    public static List<Day> days(List<TeslaWeatherHour> hours, ZoneId zone, LocalDate today) {
        Map<LocalDate, List<TeslaWeatherHour>> byDate = new LinkedHashMap<>();
        for (TeslaWeatherHour hour : hours) {
            LocalDate date = LocalDate.ofInstant(hour.time(), zone);
            if (!date.isBefore(today) && date.isBefore(today.plusDays(FORECAST_DAYS))) {
                byDate.computeIfAbsent(date, d -> new ArrayList<>()).add(hour);
            }
        }
        List<Day> days = new ArrayList<>();
        byDate.forEach((date, list) -> {
            Double min = list.stream().map(TeslaWeatherHour::temperature).filter(t -> t != null)
                    .min(Double::compare).orElse(null);
            Double max = list.stream().map(TeslaWeatherHour::temperature).filter(t -> t != null)
                    .max(Double::compare).orElse(null);
            if (min == null) {
                return;
            }
            List<Double> precipitation = list.stream().map(TeslaWeatherHour::precipitation)
                    .filter(p -> p != null).toList();
            Double sum = precipitation.isEmpty() ? null
                    : Math.round(precipitation.stream().mapToDouble(Double::doubleValue).sum() * 10.0) / 10.0;
            days.add(new Day(date, min, max, sum, mostCommonIcon(list)));
        });
        return days;
    }

    public static boolean isWet(TeslaWeatherHour hour) {
        return (hour.precipitation() != null && hour.precipitation() >= WET_MM)
                || (hour.condition() != null && WET_CONDITIONS.contains(hour.condition()));
    }

    static boolean isFrost(TeslaWeatherHour hour, double thresholdC) {
        return hour.temperature() != null && hour.temperature() <= thresholdC;
    }

    /** Index of the newest hour that has started, else the first hour; -1 without hours. */
    static int currentIndex(List<TeslaWeatherHour> hours, Instant now) {
        if (hours.isEmpty()) {
            return -1;
        }
        int index = 0;
        for (int i = 0; i < hours.size(); i++) {
            if (!hours.get(i).time().isAfter(now)) {
                index = i;
            }
        }
        return index;
    }

    private static Instant firstWithin(List<TeslaWeatherHour> hours, Instant until,
                                       java.util.function.Predicate<TeslaWeatherHour> test) {
        for (TeslaWeatherHour hour : hours) {
            if (hour.time().isAfter(until)) {
                return null;
            }
            if (test.test(hour)) {
                return hour.time();
            }
        }
        return null;
    }

    private static String mostCommonIcon(List<TeslaWeatherHour> hours) {
        Map<String, Long> counts = hours.stream().map(TeslaWeatherHour::icon).filter(i -> i != null)
                .collect(Collectors.groupingBy(Function.identity(), LinkedHashMap::new, Collectors.counting()));
        return counts.entrySet().stream().max(Comparator.comparingLong(Map.Entry::getValue))
                .map(Map.Entry::getKey).orElse(null);
    }
}
