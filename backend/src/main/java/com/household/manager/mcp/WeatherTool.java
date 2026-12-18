package com.household.manager.mcp;

import com.household.manager.dto.WeatherConditions;
import com.household.manager.dto.WeatherForecastDay;
import com.household.manager.dto.WeatherOverviewResponse;
import com.household.manager.dto.WeatherWarning;
import com.household.manager.entitystate.EntityStateService;
import com.household.manager.entitystate.mapper.EntityStateResponseMapper;
import com.household.manager.model.entity.EntityState;
import com.household.manager.rainradar.RainRadarPollingService;
import com.household.manager.service.DwdWeatherService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Read-only: DWD weather at home (now, today, tomorrow, warnings) and the rain radar over the house. */
@Component
@RequiredArgsConstructor
class WeatherTool implements McpTool {

    private final DwdWeatherService dwdWeatherService;
    private final EntityStateService entityStateService;
    private final EntityStateResponseMapper entityMapper;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Override
    public String name() {
        return "get_weather";
    }

    @Override
    public String description() {
        return "Wetter zu Hause: aktuell, heute und morgen (DWD), amtliche Unwetterwarnungen und ob es laut "
                + "Regenradar über dem Haus regnet oder gleich regnen wird. Nur lesen.";
    }

    @Override
    public ObjectNode inputSchema() {
        return McpReadTexts.noArguments(objectMapper);
    }

    @Override
    public String call(JsonNode arguments) {
        return McpReadTexts.lines(
                McpReadTexts.part("Wetter", this::forecast),
                McpReadTexts.part("Regenradar", this::rainRadar));
    }

    private String forecast() {
        WeatherOverviewResponse overview = dwdWeatherService.getOverview();
        LocalDate today = LocalDate.now(clock);
        List<String> lines = new ArrayList<>();
        WeatherConditions current = overview.getCurrent();
        if (current != null) {
            lines.add("Jetzt " + McpReadTexts.number(current.getTemperature(), 1) + " °C"
                    + (current.getWindSpeed() == null ? ""
                    : ", Wind " + McpReadTexts.number(current.getWindSpeed(), 0) + " km/h") + ".");
        }
        if (overview.getDailyForecast() != null) {
            for (WeatherForecastDay day : overview.getDailyForecast()) {
                if (today.equals(day.getDate())) {
                    lines.add("Heute " + dayText(day));
                } else if (today.plusDays(1).equals(day.getDate())) {
                    lines.add("Morgen " + dayText(day));
                }
            }
        }
        if (overview.getNextRain() != null) {
            lines.add("Nächster Regen laut Vorhersage: " + McpReadTexts.when(overview.getNextRain(), today) + ".");
        }
        List<WeatherWarning> warnings = overview.getWarnings() == null ? List.of() : overview.getWarnings();
        if (warnings.isEmpty()) {
            lines.add("Keine Wetterwarnungen.");
        }
        for (WeatherWarning warning : warnings) {
            String headline = warning.getHeadline() != null ? warning.getHeadline() : warning.getEvent();
            lines.add("Warnung: " + headline
                    + (warning.getEnd() == null ? "" : " bis " + McpReadTexts.when(warning.getEnd(), today)) + ".");
        }
        return String.join("\n", lines);
    }

    private static String dayText(WeatherForecastDay day) {
        String text = McpReadTexts.number(day.getTemperatureMin(), 0) + " bis "
                + McpReadTexts.number(day.getTemperatureMax(), 0) + " °C";
        BigDecimal rain = day.getPrecipitation();
        if (rain != null) {
            text += rain.signum() > 0 ? ", " + McpReadTexts.number(rain, 1) + " mm Niederschlag" : ", trocken";
        }
        if (day.getWindGust() != null) {
            text += ", Böen bis " + McpReadTexts.number(day.getWindGust(), 0) + " km/h";
        }
        return text + ".";
    }

    private String rainRadar() {
        EntityState raining = entityStateService.getByEntityId(RainRadarPollingService.RAINING_ENTITY_ID).orElse(null);
        if (raining == null || !("on".equals(raining.getState()) || "off".equals(raining.getState()))) {
            return "Regenradar: keine aktuellen Daten.";
        }
        Map<String, Object> attributes = entityMapper.parseAttributes(raining.getAttributes());
        if ("on".equals(raining.getState())) {
            Object mm = attributes.get("mmPerHour");
            return "Regenradar: Es regnet gerade über dem Haus"
                    + (mm instanceof Number n ? " (" + McpReadTexts.number(n.doubleValue(), 1) + " mm/h)" : "") + ".";
        }
        Object expected = attributes.get("expectedRainAt");
        if (expected != null) {
            try {
                LocalDateTime at = LocalDateTime.parse(String.valueOf(expected));
                return "Regenradar: Gerade trocken, Regen ab etwa "
                        + McpReadTexts.when(at, LocalDate.now(clock)) + " erwartet.";
            } catch (RuntimeException ignored) {
                // unreadable time: fall through to "dry"
            }
        }
        return "Regenradar: Trocken, in den nächsten zwei Stunden kein Regen erwartet.";
    }
}
