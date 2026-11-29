package com.household.manager.tesla.fleet;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.TextNode;
import com.hivemq.client.mqtt.MqttClient;
import com.hivemq.client.mqtt.datatypes.MqttQos;
import com.hivemq.client.mqtt.mqtt3.Mqtt3AsyncClient;
import com.hivemq.client.mqtt.mqtt3.message.publish.Mqtt3Publish;
import com.household.manager.tesla.TeslaVehicleService;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Receives Fleet Telemetry from the broker ({@code <base>/<vin>/v/<field>} and
 * {@code <base>/<vin>/connectivity}), merges the signals of a short window per car and hands
 * them to {@link TeslaVehicleService#applyTelemetry}. All handling runs on one thread, so the
 * signals of one car are never reordered. Never throws into the MQTT client.
 */
@Slf4j
@Component
public class TeslaTelemetryListener {

    private final TeslaFleetProperties properties;
    private final TeslaVehicleService vehicleService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "tesla-telemetry");
        thread.setDaemon(true);
        return thread;
    });

    /** Signals since the last flush, per VIN (only touched on {@link #executor}). */
    private final Map<String, Map<String, JsonNode>> pending = new HashMap<>();
    /** Every signal seen since startup, per VIN (only touched on {@link #executor}). */
    private final Map<String, Map<String, JsonNode>> latest = new HashMap<>();

    private volatile Mqtt3AsyncClient client;

    public TeslaTelemetryListener(TeslaFleetProperties properties, TeslaVehicleService vehicleService,
                                  ObjectMapper objectMapper, Clock clock) {
        this.properties = properties;
        this.vehicleService = vehicleService;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        TeslaFleetProperties.Telemetry telemetry = properties.getTelemetry();
        if (!telemetry.isEnabled() || telemetry.getMqttPassword() == null || telemetry.getMqttPassword().isBlank()) {
            log.info("Tesla telemetry listener disabled (no MQTT password or switched off)");
            return;
        }
        try {
            Mqtt3AsyncClient built = MqttClient.builder()
                    .useMqttVersion3()
                    .identifier(telemetry.getMqttClientId())
                    .serverHost(telemetry.getMqttHost())
                    .serverPort(telemetry.getMqttPort())
                    .automaticReconnectWithDefaultConfig()
                    .addConnectedListener(ctx -> subscribe())
                    .addDisconnectedListener(ctx -> log.debug("Tesla telemetry MQTT disconnected: {}",
                            ctx.getCause().getMessage()))
                    .buildAsync();
            client = built;
            built.connectWith()
                    .simpleAuth()
                    .username(telemetry.getMqttUsername())
                    .password(telemetry.getMqttPassword().getBytes(StandardCharsets.UTF_8))
                    .applySimpleAuth()
                    .send()
                    .whenComplete((ack, error) -> {
                        if (error != null) {
                            log.warn("Tesla telemetry MQTT connect failed (auto reconnect runs): {}", error.getMessage());
                        }
                    });
        } catch (RuntimeException ex) {
            log.warn("Tesla telemetry listener not started: {}", ex.getMessage());
        }
    }

    private void subscribe() {
        Mqtt3AsyncClient current = client;
        if (current == null) {
            return;
        }
        String base = properties.getTelemetry().getTopicBase();
        for (String filter : List.of(base + "/+/v/+", base + "/+/connectivity")) {
            current.subscribeWith()
                    .topicFilter(filter)
                    .qos(MqttQos.AT_LEAST_ONCE)
                    .callback(this::onMessage)
                    .executor(executor)
                    .send()
                    .whenComplete((ack, error) -> {
                        if (error != null) {
                            log.warn("Tesla telemetry subscribe to {} failed: {}", filter, error.getMessage());
                        } else {
                            log.info("Tesla telemetry subscribed to {}", filter);
                        }
                    });
        }
    }

    void onMessage(Mqtt3Publish publish) {
        try {
            handle(publish.getTopic().toString(), new String(publish.getPayloadAsBytes(), StandardCharsets.UTF_8));
        } catch (RuntimeException ex) {
            log.warn("Tesla telemetry message on {} not processed: {}", publish.getTopic(), ex.getMessage());
        }
    }

    /** Runs on {@link #executor}. Package-private for tests (which call {@link #flush} directly). */
    void handle(String topic, String payload) {
        String base = properties.getTelemetry().getTopicBase();
        if (!topic.startsWith(base + "/")) {
            return;
        }
        String[] parts = topic.substring(base.length() + 1).split("/");
        String vin;
        String field;
        if (parts.length == 3 && "v".equals(parts[1])) {
            vin = parts[0];
            field = parts[2];
        } else if (parts.length == 2 && "connectivity".equals(parts[1])) {
            vin = parts[0];
            field = TeslaTelemetryMapper.CONNECTIVITY;
        } else {
            return;
        }
        JsonNode value = parse(payload);
        Map<String, JsonNode> carPending = pending.computeIfAbsent(vin, v -> new HashMap<>());
        boolean first = carPending.isEmpty();
        carPending.put(field, value);
        latest.computeIfAbsent(vin, v -> new HashMap<>()).put(field, value);
        if (first) {
            executor.schedule(() -> flush(vin), properties.getTelemetry().getFlushDelayMs(), TimeUnit.MILLISECONDS);
        }
    }

    void flush(String vin) {
        Map<String, JsonNode> batch = pending.remove(vin);
        if (batch == null || batch.isEmpty()) {
            return;
        }
        Map<String, JsonNode> all = Map.copyOf(latest.getOrDefault(vin, Map.of()));
        try {
            vehicleService.applyTelemetry(vin,
                    snapshot -> TeslaTelemetryMapper.apply(snapshot, batch, all, clock.instant()));
        } catch (RuntimeException ex) {
            log.warn("Tesla telemetry for {} not applied: {}", vin, ex.getMessage());
        }
    }

    private JsonNode parse(String payload) {
        try {
            return objectMapper.readTree(payload);
        } catch (Exception ex) {
            // plain, unquoted strings are taken as text
            return TextNode.valueOf(payload.trim());
        }
    }

    @PreDestroy
    public void stop() {
        Mqtt3AsyncClient current = client;
        if (current != null) {
            try {
                current.disconnect();
            } catch (RuntimeException ignored) {
                // shutting down anyway
            }
        }
        executor.shutdownNow();
    }
}
