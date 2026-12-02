package com.household.manager.flowengine.nodes;

import com.household.manager.audit.AuditService;
import com.household.manager.flowengine.ConcurrentNodeHandler;
import com.household.manager.flowengine.FlowMessage;
import com.household.manager.flowengine.NodeContext;
import com.household.manager.flowengine.NodeFieldDescriptor;
import com.household.manager.flowengine.NodeFieldType;
import com.household.manager.flowengine.NodeResult;
import com.household.manager.flowengine.model.NodeConfig;
import com.household.manager.service.SmartDeviceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Aktions-Node: schaltet ein SmartDevice (Kasa/Tapo/Meross) ein oder aus.
 * Der resultierende Entity-Zustand kann weitere Flows triggern — gegen
 * Ping-Pong zwischen Flows schützt die rate-limit-Node (Editor-Empfehlung).
 * Several switch nodes behind one fan-out run in parallel ({@link ConcurrentNodeHandler}).
 */
@Component
@RequiredArgsConstructor
public class SwitchDeviceNodeHandler implements ConcurrentNodeHandler {

    private final SmartDeviceService smartDeviceService;
    private final AuditService auditService;

    @Override
    public String type() {
        return "switch-device";
    }

    @Override
    public int outputPorts() {
        return 1;
    }

    @Override
    public List<String> validate(NodeConfig config) {
        List<String> errors = new ArrayList<>();
        if (config.integer("deviceId").isEmpty()) {
            errors.add("deviceId fehlt");
        }
        String action = config.string("action").orElse(null);
        if (action == null || (!action.equals("on") && !action.equals("off"))) {
            errors.add("action muss 'on' oder 'off' sein");
        }
        return errors;
    }

    @Override
    public NodeResult handle(FlowMessage message, NodeConfig config, NodeContext ctx) {
        long deviceId = config.integer("deviceId").orElseThrow().longValue();
        String action = config.string("action").orElse("on");
        if ("on".equals(action)) {
            smartDeviceService.turnOn(deviceId);
        } else {
            smartDeviceService.turnOff(deviceId);
        }
        auditService.record("switch.device", deviceId + " -> " + action);
        return NodeResult.single(message);
    }

    @Override
    public List<NodeFieldDescriptor> fields() {
        return List.of(
                NodeFieldDescriptor.field("deviceId", "Gerät", NodeFieldType.DEVICE_REF, true),
                NodeFieldDescriptor.enumField("action", "Aktion", true, List.of("on", "off")));
    }
}
