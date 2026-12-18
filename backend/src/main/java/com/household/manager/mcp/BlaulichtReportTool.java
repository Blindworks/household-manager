package com.household.manager.mcp;

import com.household.manager.blaulicht.BlaulichtQueryService;
import com.household.manager.blaulicht.dto.BlaulichtBriefingDto;
import com.household.manager.blaulicht.dto.BlaulichtEventDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;

/** Read-only: police and NINA reports of the current or last night, as the morning briefing tells them. */
@Component
@RequiredArgsConstructor
class BlaulichtReportTool implements McpTool {

    static final int MAX_EVENTS = 5;

    private final BlaulichtQueryService blaulichtQueryService;
    private final ObjectMapper objectMapper;

    @Override
    public String name() {
        return "get_blaulicht_report";
    }

    @Override
    public String description() {
        return "Blaulicht-Meldungen (Polizei und Warnungen) für Bad Vilbel und Umgebung von heute Nacht: "
                + "Zusammenfassung und die einzelnen Fälle. Nur lesen.";
    }

    @Override
    public ObjectNode inputSchema() {
        return McpReadTexts.noArguments(objectMapper);
    }

    @Override
    public String call(JsonNode arguments) {
        BlaulichtBriefingDto briefing = blaulichtQueryService.briefing();
        List<String> lines = new ArrayList<>();
        lines.add(briefing.text());
        if (briefing.addendumText() != null && !briefing.addendumText().isBlank()) {
            lines.add(briefing.addendumText());
        }
        List<BlaulichtEventDto> events = briefing.events() == null ? List.of() : briefing.events();
        events.stream().limit(MAX_EVENTS).map(BlaulichtReportTool::eventLine).forEach(lines::add);
        if (events.size() > MAX_EVENTS) {
            lines.add("Dazu " + (events.size() - MAX_EVENTS) + " weitere Meldungen.");
        }
        return McpReadTexts.lines(lines);
    }

    private static String eventLine(BlaulichtEventDto event) {
        String place = event.locality() == null ? "" : event.locality() + (event.nearby() ? " (Nachbarort)" : "") + ": ";
        return "- " + place + event.title();
    }
}
