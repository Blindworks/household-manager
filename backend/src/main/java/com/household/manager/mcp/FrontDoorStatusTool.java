package com.household.manager.mcp;

import com.household.manager.nuki.dto.NukiLockResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/** Reads the front door lock. */
@Component
@RequiredArgsConstructor
class FrontDoorStatusTool implements McpTool {

    private final FrontDoorResolver resolver;
    private final ObjectMapper objectMapper;

    @Override
    public String name() {
        return "get_front_door_status";
    }

    @Override
    public String description() {
        return "Sagt, ob die Haustür offen oder geschlossen ist und ob das Schloss verriegelt ist.";
    }

    @Override
    public ObjectNode inputSchema() {
        ObjectNode schema = objectMapper.createObjectNode();
        schema.put("type", "object");
        schema.putObject("properties");
        return schema;
    }

    @Override
    public String call(JsonNode arguments) {
        NukiLockResponse lock = resolver.frontDoor();
        return FrontDoorTexts.describe(lock, resolver.doorOpen(lock));
    }
}
