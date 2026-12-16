package com.household.manager.mcp;

import com.household.manager.nuki.NukiLockAction;
import com.household.manager.nuki.NukiLockService;
import com.household.manager.nuki.dto.NukiLockResponse;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Opens (unlatches) the front door by voice. Two safeguards, both enforced here, not in a prompt:
 * the Tesla must stand at home ({@link CarAtHomeCheck}, checked on both calls), and opening takes
 * two calls: the first only returns a one-time code, the second must bring it back within
 * {@link #CODE_VALIDITY}, not sooner than {@link #MIN_CONFIRM_DELAY}. Asking the driver in between
 * is up to the assistant; the server only guarantees a second, deliberate call. A wrong, late or
 * too early code is used up, the next attempt starts over.
 */
@Component
class FrontDoorOpenTool implements McpTool {

    static final String CODE_ARGUMENT = "confirmation_code";
    static final Duration CODE_VALIDITY = Duration.ofSeconds(90);
    static final Duration MIN_CONFIRM_DELAY = Duration.ofSeconds(3);

    private record PendingConfirmation(String code, Instant issuedAt) {
    }

    private final FrontDoorResolver resolver;
    private final NukiLockService lockService;
    private final CarAtHomeCheck carAtHomeCheck;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final AtomicReference<PendingConfirmation> pending = new AtomicReference<>();

    FrontDoorOpenTool(FrontDoorResolver resolver, NukiLockService lockService, CarAtHomeCheck carAtHomeCheck,
                      ObjectMapper objectMapper, Clock clock) {
        this.resolver = resolver;
        this.lockService = lockService;
        this.carAtHomeCheck = carAtHomeCheck;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    public String name() {
        return "open_front_door";
    }

    @Override
    public String description() {
        return "Öffnet die Haustür (Schloss entriegeln und Falle ziehen). Geht nur, wenn das Auto zu Hause steht. "
                + "Zuerst ohne " + CODE_ARGUMENT + " aufrufen: dann kommt ein Code zurück. Frag den Fahrer, ob die "
                + "Haustür wirklich geöffnet werden soll, und ruf das Werkzeug nur nach einem klaren Ja erneut mit "
                + "diesem Code auf.";
    }

    @Override
    public ObjectNode inputSchema() {
        ObjectNode schema = objectMapper.createObjectNode();
        schema.put("type", "object");
        schema.putObject("properties").putObject(CODE_ARGUMENT)
                .put("type", "string")
                .put("description", "Der Code aus dem ersten Aufruf, erst nach dem Ja des Fahrers.");
        return schema;
    }

    @Override
    public String call(JsonNode arguments) {
        NukiLockResponse door = resolver.frontDoor();
        carAtHomeCheck.requireCarAtHome();
        String code = codeFrom(arguments);
        if (code == null) {
            return ask(door);
        }
        confirm(code);
        lockService.executeAction(door.smartlockId(), NukiLockAction.UNLATCH);
        return "Die Haustür wird geöffnet.";
    }

    private String ask(NukiLockResponse door) {
        if (Boolean.TRUE.equals(resolver.doorOpen(door))) {
            pending.set(null);
            return "Die Haustür steht schon offen.";
        }
        String code = String.format("%04d", random.nextInt(10_000));
        pending.set(new PendingConfirmation(code, clock.instant()));
        return "Noch nicht geöffnet. Frag den Fahrer: „Soll ich die Haustür wirklich öffnen?“ Nur bei einem klaren Ja "
                + "ruf open_front_door erneut mit " + CODE_ARGUMENT + " \"" + code + "\" auf. Der Code gilt "
                + CODE_VALIDITY.toSeconds() + " Sekunden.";
    }

    private void confirm(String code) {
        PendingConfirmation confirmation = pending.getAndSet(null);
        if (confirmation == null) {
            throw new McpToolException("Es liegt keine Rückfrage vor. Ruf open_front_door zuerst ohne Code auf.");
        }
        Duration age = Duration.between(confirmation.issuedAt(), clock.instant());
        if (age.compareTo(CODE_VALIDITY) > 0) {
            throw new McpToolException("Der Code ist abgelaufen. Ruf open_front_door ohne Code auf und frag erneut.");
        }
        if (age.compareTo(MIN_CONFIRM_DELAY) < 0) {
            throw new McpToolException("Zu schnell bestätigt. Frag zuerst den Fahrer und starte neu ohne Code.");
        }
        if (!confirmation.code().equals(code)) {
            throw new McpToolException("Falscher Code. Die Haustür bleibt zu. Starte neu ohne Code.");
        }
    }

    private static String codeFrom(JsonNode arguments) {
        if (arguments == null || !arguments.hasNonNull(CODE_ARGUMENT)) {
            return null;
        }
        String code = arguments.get(CODE_ARGUMENT).asString().trim();
        return code.isEmpty() ? null : code;
    }
}
