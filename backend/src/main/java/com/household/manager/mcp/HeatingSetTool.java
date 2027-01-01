package com.household.manager.mcp;

import com.household.manager.tapo.hub.ThermostatMode;
import com.household.manager.thermostat.ThermostatDto;
import com.household.manager.thermostat.ThermostatService;
import com.household.manager.thermostat.ThermostatSetpointService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Sets the heating of one room, a group or the whole house. Goes through
 * {@link ThermostatSetpointService} like the tablet, so a thermostat with a room sensor gets the
 * value as its room target. No confirmation step: everything here can be undone by voice.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class HeatingSetTool implements McpTool {

    /** 5 °C means "off" on the device, so off is its own mode; the upper end guards against mishearing. */
    static final double MIN_TEMPERATURE = 6.0;
    static final double MAX_TEMPERATURE = 24.0;

    private static final String ROOM = "room";
    private static final String TEMPERATURE = "temperature";
    private static final String MODE = "mode";

    private final ThermostatService thermostatService;
    private final ThermostatSetpointService setpointService;
    private final ObjectMapper objectMapper;

    @Override
    public String name() {
        return "set_heating";
    }

    @Override
    public String description() {
        return "Stellt die Heizung in einem Raum, einer Gruppe oder überall: entweder temperature (Wunschtemperatur) "
                + "oder mode. Für „wärmer“ oder „kälter“ zuerst mit get_heating_status den Sollwert lesen und "
                + "um 1 Grad ändern.";
    }

    @Override
    public ObjectNode inputSchema() {
        ObjectNode schema = objectMapper.createObjectNode();
        schema.put("type", "object");
        ObjectNode properties = schema.putObject("properties");
        properties.putObject(ROOM).put("type", "string")
                .put("description", "Name des Raums oder der Gruppe aus get_heating_status. „alle“ nur, wenn "
                        + "ausdrücklich das ganze Haus gemeint ist.");
        properties.putObject(TEMPERATURE).put("type", "number")
                .put("minimum", MIN_TEMPERATURE).put("maximum", MAX_TEMPERATURE)
                .put("description", "Wunschtemperatur in °C, in Schritten von 0,5.");
        ObjectNode mode = properties.putObject(MODE).put("type", "string")
                .put("description", "on = wieder einschalten, off = aus, frost_protection = Frostschutz. "
                        + "Nicht zusammen mit temperature.");
        mode.putArray("enum").add("on").add("off").add("frost_protection");
        schema.putArray("required").add(ROOM);
        return schema;
    }

    @Override
    public String call(JsonNode arguments) {
        Double temperature = temperature(arguments.path(TEMPERATURE));
        ThermostatMode mode = mode(arguments.path(MODE));
        if ((temperature == null) == (mode == null)) {
            throw new McpToolException("Bitte entweder temperature oder mode angeben.");
        }
        List<ThermostatDto> targets =
                HeatingTargets.resolve(thermostatService.list(), arguments.path(ROOM).asString(""));
        return temperature != null
                ? apply(targets, t -> setTemperature(t, temperature))
                : apply(targets, t -> setMode(t, mode));
    }

    private String setTemperature(ThermostatDto thermostat, double temperature) {
        if (thermostat.mode() == ThermostatMode.FROST_PROTECTION) {
            // A target alone would leave the frost protection on and the room cold
            setpointService.setMode(thermostat.id(), ThermostatMode.MANUAL);
        }
        setpointService.setTarget(thermostat.id(), temperature);
        return "auf " + McpReadTexts.number(temperature, 1) + " °C gestellt";
    }

    private String setMode(ThermostatDto thermostat, ThermostatMode mode) {
        setpointService.setMode(thermostat.id(), mode);
        return switch (mode) {
            case OFF -> "ausgeschaltet";
            case FROST_PROTECTION -> "auf Frostschutz gestellt";
            case MANUAL -> "eingeschaltet";
        };
    }

    /** One broken thermostat must not stop the others; the answer names every one. */
    private String apply(List<ThermostatDto> targets, Function<ThermostatDto, String> action) {
        List<String> lines = new ArrayList<>();
        boolean anyDone = false;
        for (ThermostatDto thermostat : targets) {
            String name = HeatingTargets.displayName(thermostat);
            if (!thermostat.online()) {
                lines.add(name + ": nicht erreichbar, nichts geändert.");
                continue;
            }
            try {
                lines.add(name + ": " + action.apply(thermostat) + ".");
                anyDone = true;
            } catch (RuntimeException ex) {
                log.warn("MCP heating: thermostat {} failed", thermostat.id(), ex);
                lines.add(name + ": hat nicht geklappt.");
            }
        }
        String text = McpReadTexts.lines(lines);
        if (!anyDone) {
            throw new McpToolException(text);
        }
        return text;
    }

    private static Double temperature(JsonNode node) {
        if (node.isMissingNode() || node.isNull()) {
            return null;
        }
        double value;
        try {
            value = node.isNumber() ? node.doubleValue() : Double.parseDouble(node.asString("").trim().replace(',', '.'));
        } catch (NumberFormatException ex) {
            throw invalidTemperature();
        }
        if (!Double.isFinite(value) || value < MIN_TEMPERATURE || value > MAX_TEMPERATURE
                || value * 2 != Math.rint(value * 2)) {
            throw invalidTemperature();
        }
        return value;
    }

    private static McpToolException invalidTemperature() {
        return new McpToolException("Möglich sind 6 bis 24 °C in Schritten von 0,5 Grad. Zum Ausschalten mode off.");
    }

    private static ThermostatMode mode(JsonNode node) {
        if (node.isMissingNode() || node.isNull()) {
            return null;
        }
        return switch (node.asString("").trim().toLowerCase(Locale.ROOT)) {
            case "on" -> ThermostatMode.MANUAL;
            case "off" -> ThermostatMode.OFF;
            case "frost_protection" -> ThermostatMode.FROST_PROTECTION;
            default -> throw new McpToolException("Für mode sind nur on, off und frost_protection möglich.");
        };
    }
}
