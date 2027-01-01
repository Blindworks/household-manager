package com.household.manager.mcp;

import com.household.manager.dto.CurrentTemperatureReading;
import com.household.manager.service.TemperatureSeriesService;
import com.household.manager.thermostat.ThermostatDto;
import com.household.manager.thermostat.ThermostatService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Read-only: temperature, target and state of every thermostat. */
@Slf4j
@Component
@RequiredArgsConstructor
class HeatingStatusTool implements McpTool {

    private final ThermostatService thermostatService;
    private final TemperatureSeriesService temperatureSeriesService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Override
    public String name() {
        return "get_heating_status";
    }

    @Override
    public String description() {
        return "Heizung: je Raum Temperatur, Sollwert und ob gerade geheizt wird, sowie die Namen der Räume "
                + "für set_heating. Nur lesen.";
    }

    @Override
    public ObjectNode inputSchema() {
        return McpReadTexts.noArguments(objectMapper);
    }

    @Override
    public String call(JsonNode arguments) {
        List<ThermostatDto> thermostats = thermostatService.list();
        if (thermostats.isEmpty()) {
            return "Es ist kein Thermostat eingerichtet.";
        }
        Map<String, CurrentTemperatureReading> rooms = roomReadings();
        return McpReadTexts.lines(thermostats.stream().map(t -> describe(t, rooms.get(t.roomSensorId()))).toList());
    }

    private String describe(ThermostatDto thermostat, CurrentTemperatureReading room) {
        String name = HeatingTargets.displayName(thermostat)
                + (HeatingTargets.isGrouped(thermostat) ? " (Gruppe " + thermostat.groupName().trim() + ")" : "");
        List<String> facts = new ArrayList<>();
        if (isFresh(room)) {
            facts.add(McpReadTexts.number(room.getTemperature(), 1) + " °C im Raum");
        } else if (thermostat.online() && thermostat.currentTemp() != null) {
            facts.add(McpReadTexts.number(thermostat.currentTemp(), 1) + " °C am Heizkörper");
        }
        if (!thermostat.online()) {
            facts.add("Thermostat nicht erreichbar");
            return name + ": " + String.join(", ", facts) + ".";
        }
        facts.add(switch (thermostat.mode()) {
            case OFF -> "Heizung aus";
            case FROST_PROTECTION -> "Frostschutz";
            case MANUAL -> (thermostat.userTarget() == null ? "Soll unbekannt"
                    : "Soll " + McpReadTexts.number(thermostat.userTarget(), 1) + " °C")
                    + (thermostat.heating() ? ", heizt gerade" : ", heizt gerade nicht");
        });
        if (thermostat.batteryLow()) {
            facts.add("Batterie schwach");
        }
        return name + ": " + String.join(", ", facts) + ".";
    }

    private boolean isFresh(CurrentTemperatureReading room) {
        return room != null && room.getTemperature() != null && room.getMeasuredAt() != null
                && !room.getMeasuredAt().isBefore(LocalDateTime.now(clock).minus(HouseStatusTool.STALE_AFTER));
    }

    /** Without room readings the answer falls back to the radiator temperatures. */
    private Map<String, CurrentTemperatureReading> roomReadings() {
        try {
            return temperatureSeriesService.getCurrent().stream().filter(r -> r.getSensorId() != null)
                    .collect(Collectors.toMap(CurrentTemperatureReading::getSensorId, Function.identity(), (a, b) -> a));
        } catch (RuntimeException ex) {
            log.warn("MCP heating status without room temperatures: {}", ex.toString());
            return new HashMap<>();
        }
    }
}
