package com.household.manager.mcp;

import com.household.manager.entitystate.EntityStateService;
import com.household.manager.laundry.LaundryDryingService;
import com.household.manager.laundry.LaundryStateView;
import com.household.manager.model.entity.EntityState;
import com.household.manager.washerdryer.MachineMode;
import com.household.manager.washerdryer.WasherDryerDetector;
import com.household.manager.washerdryer.WasherDryerState;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Read-only: washing machine or dryer, dishwasher and the laundry drying in the cellar.
 * "Fertig" comes from the helpers the flows set (cleared when someone taps the hub card),
 * which machine runs on the shared plug from the washer/dryer detection.
 */
@Component
@RequiredArgsConstructor
class ApplianceStatusTool implements McpTool {

    static final String WASHER_RUNNING = "input_boolean.manual_waschmaschine_laeuft";
    static final String WASHER_DONE = "input_boolean.manual_waschmaschine_fertig";
    static final String DISHWASHER_RUNNING = "input_boolean.manual_spuelmaschine_laeuft";
    static final String DISHWASHER_DONE = "input_boolean.manual_spuelmaschine_fertig";

    private final EntityStateService entityStateService;
    private final WasherDryerDetector washerDryerDetector;
    private final LaundryDryingService laundryDryingService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Override
    public String name() {
        return "get_appliance_status";
    }

    @Override
    public String description() {
        return "Status von Waschmaschine, Trockner und Spülmaschine (läuft seit, fertig seit) und wann die "
                + "Wäsche im Keller voraussichtlich trocken ist. Eine Restlaufzeit der Maschinen ist nicht "
                + "bekannt. Nur lesen.";
    }

    @Override
    public ObjectNode inputSchema() {
        return McpReadTexts.noArguments(objectMapper);
    }

    @Override
    public String call(JsonNode arguments) {
        return McpReadTexts.lines(
                McpReadTexts.part("Waschmaschine/Trockner", this::washerDryer),
                McpReadTexts.part("Spülmaschine", this::dishwasher),
                McpReadTexts.part("Wäsche im Keller", this::laundry));
    }

    private String washerDryer() {
        LocalDate today = LocalDate.now(clock);
        WasherDryerState state = washerDryerDetector.current();
        if (state != null && state.mode() != null && state.mode().isRunning()) {
            String since = state.runningSince() == null ? ""
                    : " seit " + McpReadTexts.when(state.runningSince(), today);
            return switch (state.mode()) {
                case DRYER -> "Trockner läuft" + since + ".";
                case STARTING -> "Waschmaschine oder Trockner läuft an" + since + ".";
                default -> "Waschmaschine läuft" + since + ".";
            };
        }
        String machine = state != null && state.lastFinished() == MachineMode.DRYER ? "Trockner" : "Waschmaschine";
        Optional<String> done = onSince(WASHER_DONE, today);
        if (done.isPresent()) {
            return machine + " ist fertig" + done.get() + ".";
        }
        Optional<String> running = onSince(WASHER_RUNNING, today);
        return running.map(since -> "Waschmaschine läuft" + since + ".")
                .orElse("Waschmaschine und Trockner sind aus.");
    }

    private String dishwasher() {
        LocalDate today = LocalDate.now(clock);
        Optional<String> done = onSince(DISHWASHER_DONE, today);
        if (done.isPresent()) {
            return "Spülmaschine ist fertig" + done.get() + ".";
        }
        return onSince(DISHWASHER_RUNNING, today).map(since -> "Spülmaschine läuft" + since + ".")
                .orElse("Spülmaschine ist aus.");
    }

    /** " seit 17:46" when the helper is on, "" without a time; empty when it is not on. */
    private Optional<String> onSince(String entityId, LocalDate today) {
        Optional<EntityState> helper = entityStateService.getByEntityId(entityId)
                .filter(e -> "on".equals(e.getState()));
        return helper.map(e -> e.getLastChanged() == null ? ""
                : " seit " + McpReadTexts.when(e.getLastChanged(), today));
    }

    private String laundry() {
        LaundryStateView view = laundryDryingService.currentState();
        if (view == null || view.status() == null) {
            return null;
        }
        LocalDate today = LocalDate.now(clock);
        return switch (view.status()) {
            case "maybe_dry" -> "Die Wäsche im Keller könnte jetzt trocken sein.";
            case "drying" -> {
                String since = view.startedAt() == null ? "" : " seit " + McpReadTexts.when(view.startedAt(), today);
                if (view.estimatePaused() || view.predictedDryAt() == null) {
                    yield "Wäsche im Keller trocknet" + since + ", eine Schätzung ist gerade nicht möglich.";
                }
                yield "Wäsche im Keller trocknet" + since + ", voraussichtlich trocken: "
                        + McpReadTexts.when(view.predictedDryAt(), today) + ".";
            }
            default -> null;
        };
    }
}
