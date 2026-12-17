package com.household.manager.mcp;

import com.household.manager.dto.AirQualitySensorSeries;
import com.household.manager.dto.TimeValue;
import com.household.manager.service.AirQualitySeriesService;
import com.household.manager.service.SeriesRange;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Read-only: the latest air quality values of the Amazon monitors and the outdoor Airrohr. */
@Component
@RequiredArgsConstructor
class AirQualityTool implements McpTool {

    static final Duration STALE_AFTER = Duration.ofMinutes(60);

    /** Metric key, spoken label, unit and digits, in reading order. */
    private record Metric(String key, String label, String unit, int digits) {
    }

    private static final List<Metric> METRICS = List.of(
            new Metric("iaq", "Luftqualitätsindex", "von 100 (höher ist besser)", 0),
            new Metric("pm25", "Feinstaub PM2,5", "µg/m³", 1),
            new Metric("pm10", "Feinstaub PM10", "µg/m³", 1),
            new Metric("voc", "VOC", "ppb", 0),
            new Metric("co", "CO", "ppm", 1));

    private final AirQualitySeriesService airQualitySeriesService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Override
    public String name() {
        return "get_air_quality";
    }

    @Override
    public String description() {
        return "Aktuelle Luftqualität: Luftqualitätsindex, Feinstaub, VOC und CO der Raum-Messgeräte "
                + "und Feinstaub draußen. Nur lesen.";
    }

    @Override
    public ObjectNode inputSchema() {
        return McpReadTexts.noArguments(objectMapper);
    }

    @Override
    public String call(JsonNode arguments) {
        LocalDateTime now = LocalDateTime.now(clock);
        List<String> lines = new ArrayList<>();
        for (AirQualitySensorSeries sensor : airQualitySeriesService.getSeries(SeriesRange.DAY)) {
            String line = sensorLine(sensor, now);
            if (line != null) {
                lines.add(line);
            }
        }
        return lines.isEmpty() ? "Keine Luftqualitätswerte der letzten 24 Stunden." : String.join("\n", lines);
    }

    private String sensorLine(AirQualitySensorSeries sensor, LocalDateTime now) {
        Map<String, List<TimeValue>> metrics = sensor.getMetrics();
        if (metrics == null || metrics.isEmpty()) {
            return null;
        }
        List<String> values = new ArrayList<>();
        LocalDateTime newest = null;
        for (Metric metric : METRICS) {
            List<TimeValue> points = metrics.get(metric.key());
            if (points == null || points.isEmpty()) {
                continue;
            }
            TimeValue last = points.getLast();
            values.add(metric.label() + " " + McpReadTexts.number(last.getValue(), metric.digits()) + " " + metric.unit());
            if (last.getTime() != null && (newest == null || last.getTime().isAfter(newest))) {
                newest = last.getTime();
            }
        }
        if (values.isEmpty()) {
            return null;
        }
        String stale = newest != null && Duration.between(newest, now).compareTo(STALE_AFTER) > 0
                ? " (veraltet, Stand " + McpReadTexts.when(newest, now.toLocalDate()) + ")"
                : "";
        return sensor.getName() + ": " + String.join(", ", values) + stale + ".";
    }
}
