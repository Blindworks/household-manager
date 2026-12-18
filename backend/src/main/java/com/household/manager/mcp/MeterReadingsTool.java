package com.household.manager.mcp;

import com.household.manager.dto.MeterReadingResponse;
import com.household.manager.exception.MeterReadingNotFoundException;
import com.household.manager.model.entity.MeterType;
import com.household.manager.service.MeterReadingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Read-only: latest reading of the electricity, gas and water meter and the consumption since the one before. */
@Component
@RequiredArgsConstructor
class MeterReadingsTool implements McpTool {

    private final MeterReadingService meterReadingService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Override
    public String name() {
        return "get_meter_readings";
    }

    @Override
    public String description() {
        return "Letzte Zählerstände von Strom, Gas und Wasser mit Datum und dem Verbrauch seit der "
                + "Ablesung davor. Nur lesen.";
    }

    @Override
    public ObjectNode inputSchema() {
        return McpReadTexts.noArguments(objectMapper);
    }

    @Override
    public String call(JsonNode arguments) {
        List<String> lines = new ArrayList<>();
        for (MeterType type : MeterType.values()) {
            lines.add(McpReadTexts.part(label(type), () -> line(type)));
        }
        return McpReadTexts.lines(lines);
    }

    private String line(MeterType type) {
        MeterReadingResponse reading;
        try {
            reading = meterReadingService.getLatestReading(type);
        } catch (MeterReadingNotFoundException ex) {
            return label(type) + ": noch keine Ablesung.";
        }
        String unit = unit(type);
        StringBuilder text = new StringBuilder(label(type)).append(": ")
                .append(McpReadTexts.number(reading.getReadingValue(), type == MeterType.ELECTRICITY ? 0 : 1))
                .append(' ').append(unit);
        if (reading.getReadingDate() != null) {
            text.append(" (abgelesen ")
                    .append(McpReadTexts.day(reading.getReadingDate().toLocalDate(), LocalDate.now(clock)))
                    .append(reading.isEstimated() ? ", geschätzt)" : ")");
        } else if (reading.isEstimated()) {
            text.append(" (geschätzt)");
        }
        if (reading.getConsumption() != null) {
            text.append(", Verbrauch ").append(McpReadTexts.number(reading.getConsumption(), 1)).append(' ').append(unit);
            if (reading.getDaysSinceLastReading() != null) {
                text.append(" in ").append(reading.getDaysSinceLastReading()).append(" Tagen");
            }
        }
        return text.append('.').toString();
    }

    private static String label(MeterType type) {
        return switch (type) {
            case ELECTRICITY -> "Strom";
            case GAS -> "Gas";
            case WATER -> "Wasser";
        };
    }

    private static String unit(MeterType type) {
        return type == MeterType.ELECTRICITY ? "kWh" : "m³";
    }
}
