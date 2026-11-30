package com.household.manager.tesla.weather;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Only place that knows the field names of Bright Sky's {@code /weather} answer
 * ({@code weather[]} hourly records, {@code sources[]} DWD stations). Records without a readable
 * timestamp are dropped, missing values stay {@code null}.
 */
final class BrightSkyWeatherParser {

    private BrightSkyWeatherParser() {
    }

    static TeslaWeatherSnapshot parse(JsonNode root, double latitude, double longitude, Instant fetchedAt) {
        List<TeslaWeatherHour> hours = new ArrayList<>();
        for (JsonNode record : root.path("weather")) {
            Instant time = instant(record.path("timestamp"));
            if (time == null) {
                continue;
            }
            hours.add(new TeslaWeatherHour(time,
                    decimal(record.path("temperature")),
                    decimal(record.path("precipitation")),
                    integer(record.path("precipitation_probability")),
                    text(record.path("condition")),
                    text(record.path("icon")),
                    decimal(record.path("wind_speed")),
                    decimal(record.path("wind_gust_speed")),
                    integer(record.path("cloud_cover")),
                    integer(record.path("relative_humidity")),
                    integer(record.path("source_id"))));
        }
        hours.sort(Comparator.comparing(TeslaWeatherHour::time));

        Map<Integer, TeslaWeatherSnapshot.Station> stations = new HashMap<>();
        for (JsonNode source : root.path("sources")) {
            Integer id = integer(source.path("id"));
            if (id == null) {
                continue;
            }
            Double distanceMeters = decimal(source.path("distance"));
            stations.put(id, new TeslaWeatherSnapshot.Station(text(source.path("station_name")),
                    distanceMeters == null ? null : Math.round(distanceMeters / 100.0) / 10.0));
        }
        return new TeslaWeatherSnapshot(fetchedAt, latitude, longitude, List.copyOf(hours), Map.copyOf(stations));
    }

    private static Instant instant(JsonNode node) {
        if (!node.isTextual()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(node.asText()).toInstant();
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private static Double decimal(JsonNode node) {
        return node.isNumber() ? node.asDouble() : null;
    }

    private static Integer integer(JsonNode node) {
        return node.isNumber() ? (int) Math.round(node.asDouble()) : null;
    }

    private static String text(JsonNode node) {
        return node.isTextual() && !node.asText().isBlank() ? node.asText() : null;
    }
}
