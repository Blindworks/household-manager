package com.household.manager.mcp;

import com.household.manager.config.VentilationProperties;
import com.household.manager.dto.CurrentTemperatureReading;
import com.household.manager.entitystate.EntityDomain;
import com.household.manager.entitystate.EntitySource;
import com.household.manager.entitystate.EntityStateService;
import com.household.manager.model.entity.EntityState;
import com.household.manager.service.TemperatureSeriesService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Read-only: open windows and doors plus the temperatures inside and outside. */
@Component
@RequiredArgsConstructor
class HouseStatusTool implements McpTool {

    /**
     * Zigbee contacts count only when named "Fenster …": the gas meter has a reed contact that is
     * always on. Dirigera has only window and door contacts. Same rule as the hub's window cards.
     */
    static final String ZIGBEE_WINDOW_PREFIX = "binary_sensor.zigbee_fenster_";
    static final String DIRIGERA_PREFIX = "binary_sensor.dirigera_";
    static final String CONTACT_SUFFIX = "_contact";
    /** The DWD forecast is not a sensor; the weather tool reports it. */
    static final String DWD_SENSOR_ID = "weather:outdoor";
    static final Duration STALE_AFTER = Duration.ofMinutes(60);

    private final EntityStateService entityStateService;
    private final TemperatureSeriesService temperatureSeriesService;
    private final VentilationProperties ventilationProperties;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Override
    public String name() {
        return "get_house_status";
    }

    @Override
    public String description() {
        return "Hausstatus: welche Fenster und Türen offen sind (seit wann) und die Temperaturen "
                + "und Luftfeuchte in den Räumen und draußen. Nur lesen.";
    }

    @Override
    public ObjectNode inputSchema() {
        return McpReadTexts.noArguments(objectMapper);
    }

    @Override
    public String call(JsonNode arguments) {
        return McpReadTexts.lines(
                McpReadTexts.part("Fenster und Türen", this::openings),
                McpReadTexts.part("Temperaturen", this::temperatures));
    }

    private String openings() {
        LocalDate today = LocalDate.now(clock);
        List<EntityState> contacts = Stream.concat(
                        entityStateService.find(EntityDomain.BINARY_SENSOR, EntitySource.ZIGBEE).stream()
                                .filter(e -> e.getEntityId().startsWith(ZIGBEE_WINDOW_PREFIX)),
                        entityStateService.find(EntityDomain.BINARY_SENSOR, EntitySource.DIRIGERA).stream()
                                .filter(e -> e.getEntityId().startsWith(DIRIGERA_PREFIX)))
                .filter(e -> e.getEntityId().endsWith(CONTACT_SUFFIX))
                .sorted(Comparator.comparing(HouseStatusTool::displayName))
                .toList();
        List<String> open = new ArrayList<>();
        List<String> unknown = new ArrayList<>();
        for (EntityState contact : contacts) {
            String state = String.valueOf(contact.getState());
            if ("on".equals(state)) {
                String since = McpReadTexts.when(contact.getLastChanged(), today);
                open.add(displayName(contact) + (since == null ? "" : " (seit " + since + ")"));
            } else if (!"off".equals(state)) {
                unknown.add(displayName(contact));
            }
        }
        StringBuilder text = new StringBuilder(open.isEmpty()
                ? "Alle Fenster und Türen sind zu."
                : "Offen: " + String.join(", ", open) + ".");
        if (!unknown.isEmpty()) {
            text.append(" Zustand unbekannt: ").append(String.join(", ", unknown)).append('.');
        }
        return text.toString();
    }

    private String temperatures() {
        LocalDateTime now = LocalDateTime.now(clock);
        List<String> outdoorIds = ventilationProperties.getOutdoorSensorEntityIds();
        List<String> inside = new ArrayList<>();
        List<String> outside = new ArrayList<>();
        for (CurrentTemperatureReading reading : temperatureSeriesService.getCurrent()) {
            if (DWD_SENSOR_ID.equals(reading.getSensorId()) || reading.getTemperature() == null) {
                continue;
            }
            String line = reading.getName() + " " + McpReadTexts.number(reading.getTemperature(), 1) + " °C"
                    + (reading.getHumidity() == null ? ""
                    : ", " + McpReadTexts.number(reading.getHumidity(), 0) + " % Feuchte")
                    + staleNote(reading.getMeasuredAt(), now);
            if (outdoorIds != null && outdoorIds.contains(reading.getEntityId())) {
                outside.add(line);
            } else {
                inside.add(line);
            }
        }
        List<String> parts = new ArrayList<>();
        if (!outside.isEmpty()) {
            parts.add("Draußen: " + String.join("; ", outside) + ".");
        }
        parts.add(inside.isEmpty() ? "Keine Raumtemperaturen verfügbar."
                : "Räume: " + String.join("; ", inside) + ".");
        return String.join("\n", parts);
    }

    private String staleNote(LocalDateTime measuredAt, LocalDateTime now) {
        if (measuredAt == null) {
            return " (Messzeit unbekannt)";
        }
        return Duration.between(measuredAt, now).compareTo(STALE_AFTER) > 0
                ? " (veraltet, Stand " + McpReadTexts.when(measuredAt, now.toLocalDate()) + ")"
                : "";
    }

    static String displayName(EntityState entity) {
        if (entity.getCustomName() != null && !entity.getCustomName().isBlank()) {
            return entity.getCustomName();
        }
        if (entity.getFriendlyName() != null && !entity.getFriendlyName().isBlank()) {
            return entity.getFriendlyName();
        }
        return entity.getEntityId();
    }
}
