package com.household.manager.mcp;

import com.household.manager.nuki.NukiLockAction;
import com.household.manager.nuki.NukiLockService;
import com.household.manager.nuki.dto.NukiLockResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Locks the front door. Refuses while the door stands open (the bolt would keep it from closing).
 * Opening is {@link FrontDoorOpenTool} with its own safeguards; plain unlocking does not exist.
 */
@Component
@RequiredArgsConstructor
class FrontDoorLockTool implements McpTool {

    private final FrontDoorResolver resolver;
    private final NukiLockService lockService;
    private final ObjectMapper objectMapper;

    @Override
    public String name() {
        return "lock_front_door";
    }

    @Override
    public String description() {
        return "Verriegelt die Haustür.";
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
        NukiLockResponse door = resolver.frontDoor();
        if (Boolean.TRUE.equals(resolver.doorOpen(door))) {
            return "Die Haustür steht offen. Erst schließen, dann verriegle ich sie.";
        }
        if ("locked".equals(door.state())) {
            return "Die Haustür ist schon verriegelt.";
        }
        lockService.executeAction(door.smartlockId(), NukiLockAction.LOCK);
        return "Die Haustür wird verriegelt.";
    }
}
