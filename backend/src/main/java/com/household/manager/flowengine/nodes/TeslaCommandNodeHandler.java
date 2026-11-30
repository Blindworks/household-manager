package com.household.manager.flowengine.nodes;

import com.household.manager.flowengine.FlowMessage;
import com.household.manager.flowengine.NodeContext;
import com.household.manager.flowengine.NodeFieldDescriptor;
import com.household.manager.flowengine.NodeFieldType;
import com.household.manager.flowengine.NodeHandler;
import com.household.manager.flowengine.NodeResult;
import com.household.manager.flowengine.model.NodeConfig;
import com.household.manager.tesla.TeslaCommand;
import com.household.manager.tesla.TeslaDestination;
import com.household.manager.tesla.TeslaVehicleService;
import com.household.manager.tesla.navigation.TeslaNavigationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Action node: sends one command to the Tesla through the same path as the Tesla page
 * ({@link TeslaVehicleService#execute}: setup check, value check, audit as {@code FLOW:<id>}, reload).
 *
 * <p>Only commands that never open the car are offered: unlocking, frunk, trunk and venting the
 * windows are deliberately not expressible here (a flow must never open the car unattended).
 * Action {@code navigate} sends {@code destination} (a saved place name, else an address) to
 * the car's navigation through {@link TeslaNavigationService}.
 * Each run is one billed command and wakes the car. Device errors are not swallowed, so a
 * following notification only goes out when the command went through.
 */
@Component
@RequiredArgsConstructor
public class TeslaCommandNodeHandler implements NodeHandler {

    /** Flow action name → command. The single list of what a flow may send. */
    static final Map<String, TeslaCommand> ACTIONS = actions();
    /** Sends a navigation destination instead of a {@link TeslaCommand}. */
    static final String NAVIGATE = "navigate";

    private final TeslaVehicleService vehicleService;
    private final TeslaNavigationService navigationService;

    private static Map<String, TeslaCommand> actions() {
        Map<String, TeslaCommand> actions = new LinkedHashMap<>();
        actions.put("lock", TeslaCommand.LOCK);
        actions.put("climate_on", TeslaCommand.START_CLIMATE);
        actions.put("climate_off", TeslaCommand.STOP_CLIMATE);
        actions.put("defrost_on", TeslaCommand.START_DEFROST);
        actions.put("defrost_off", TeslaCommand.STOP_DEFROST);
        actions.put("charging_start", TeslaCommand.START_CHARGING);
        actions.put("charging_stop", TeslaCommand.STOP_CHARGING);
        actions.put("charge_limit", TeslaCommand.SET_CHARGE_LIMIT);
        actions.put("charging_amps", TeslaCommand.SET_CHARGING_AMPS);
        actions.put("sentry_on", TeslaCommand.ENABLE_SENTRY);
        actions.put("sentry_off", TeslaCommand.DISABLE_SENTRY);
        actions.put("charge_port_open", TeslaCommand.OPEN_CHARGE_PORT);
        actions.put("charge_port_close", TeslaCommand.CLOSE_CHARGE_PORT);
        actions.put("windows_close", TeslaCommand.CLOSE_WINDOWS);
        return java.util.Collections.unmodifiableMap(actions);
    }

    private static List<String> actionNames() {
        List<String> names = new ArrayList<>(ACTIONS.keySet());
        names.add(NAVIGATE);
        return List.copyOf(names);
    }

    @Override
    public String type() {
        return "tesla-command";
    }

    @Override
    public int outputPorts() {
        return 1;
    }

    @Override
    public List<String> validate(NodeConfig config) {
        List<String> errors = new ArrayList<>();
        if (config.string("action").filter(NAVIGATE::equals).isPresent()) {
            String destination = config.string("destination").orElse("");
            try {
                TeslaDestination.ofAddress(destination);
            } catch (IllegalArgumentException ex) {
                errors.add("destination: " + ex.getMessage());
            }
            return errors;
        }
        TeslaCommand command = config.string("action").map(ACTIONS::get).orElse(null);
        if (command == null) {
            errors.add("action muss eine von " + String.join(", ", actionNames()) + " sein");
            return errors;
        }
        if (command.takesValue()) {
            Integer value = value(config);
            if (value == null) {
                errors.add("value fehlt oder ist keine ganze Zahl");
            } else {
                try {
                    command.validate(value, null);
                } catch (IllegalArgumentException ex) {
                    errors.add(ex.getMessage());
                }
            }
        }
        return errors;
    }

    @Override
    public NodeResult handle(FlowMessage message, NodeConfig config, NodeContext ctx) {
        String action = config.string("action").orElseThrow();
        if (NAVIGATE.equals(action)) {
            vehicleService.navigate(navigationService.resolve(config.string("destination").orElse("")));
            return NodeResult.single(message);
        }
        TeslaCommand command = ACTIONS.get(action);
        vehicleService.execute(command, command.takesValue() ? value(config) : null);
        return NodeResult.single(message);
    }

    /** Parsed via String so that "80.5" is rejected instead of silently truncated. */
    private static Integer value(NodeConfig config) {
        Object raw = config.values().get("value");
        if (raw == null) {
            return null;
        }
        try {
            return Integer.parseInt(raw.toString().trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    @Override
    public List<NodeFieldDescriptor> fields() {
        return List.of(
                NodeFieldDescriptor.enumField("action", "Aktion", true, actionNames()),
                NodeFieldDescriptor.field("value", "Wert (Ladelimit % bzw. Ladestrom A)", NodeFieldType.NUMBER, false),
                NodeFieldDescriptor.field("destination", "Ziel (Name eines gespeicherten Orts oder Adresse, nur bei navigate)",
                        NodeFieldType.STRING, false));
    }
}
