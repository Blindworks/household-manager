package com.household.manager.mcp;

import com.household.manager.entitystate.EntityStateService;
import com.household.manager.nuki.NukiLockService;
import com.household.manager.nuki.dto.NukiLockResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

/** Finds "the front door": the only Nuki lock of the household plus its IKEA door contact. */
@Slf4j
@Component
@RequiredArgsConstructor
public class FrontDoorResolver {

    /** IKEA contact on the front door (on = open); same entity as DOOR_CONTACTS in the frontend. */
    static final String DOOR_CONTACT_ENTITY_ID =
            "binary_sensor.dirigera_8902573d04ff4a2bafa66e0261015acb_1_contact";

    private final NukiLockService lockService;
    private final EntityStateService entityStateService;

    public NukiLockResponse frontDoor() {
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

    /** Door leaf open per the IKEA contact; null when unknown or unavailable (never guessed). */
    Boolean doorOpenByContact() {
        try {
            return entityStateService.getByEntityId(DOOR_CONTACT_ENTITY_ID)
                    .map(entity -> switch (String.valueOf(entity.getState())) {
                        case "on" -> Boolean.TRUE;
                        case "off" -> Boolean.FALSE;
                        default -> null;
                    })
                    .orElse(null);
        } catch (RuntimeException ex) {
            log.warn("Front door contact not readable: {}", ex.getMessage());
            return null;
        }
    }

    /** Door open per the contact, else per the Nuki door sensor; null when neither knows. */
    Boolean doorOpen(NukiLockResponse lock) {
        Boolean byContact = doorOpenByContact();
        if (byContact != null) {
            return byContact;
        }
        if ("on".equals(lock.doorState())) {
            return Boolean.TRUE;
        }
        if ("off".equals(lock.doorState())) {
            return Boolean.FALSE;
        }
        return null;
    }
}
