package com.household.manager.mcp;

import com.household.manager.nuki.NukiLockService;
import com.household.manager.nuki.dto.NukiLockResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

/** Finds "the front door": the only Nuki lock of the household. */
@Component
@RequiredArgsConstructor
class FrontDoorResolver {

    private final NukiLockService lockService;

    NukiLockResponse frontDoor() {
        List<NukiLockResponse> locks = lockService.listLocks();
        if (locks.isEmpty()) {
            throw new McpToolException("Es ist kein Türschloss eingerichtet.");
        }
        if (locks.size() > 1) {
            throw new McpToolException("Mehrere Schlösser gefunden ("
                    + locks.stream().map(NukiLockResponse::name).collect(Collectors.joining(", "))
                    + "), welches die Haustür ist, ist nicht festgelegt.");
        }
        return locks.getFirst();
    }
}
