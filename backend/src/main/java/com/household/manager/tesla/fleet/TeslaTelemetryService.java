package com.household.manager.tesla.fleet;

import tools.jackson.databind.JsonNode;
import com.household.manager.audit.AuditService;
import com.household.manager.systemlog.SystemJobMonitor;
import com.household.manager.tesla.TeslaException;
import com.household.manager.tesla.TeslaSettingsService;
import com.household.manager.tesla.TeslaSource;
import com.household.manager.tesla.TeslaVehicleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Tells the car to stream Fleet Telemetry to our own server ({@code fleet-telemetry} container)
 * and renews that configuration before it expires. The field list and intervals are the only
 * definition of what the car sends; each signal is billed, so intervals are deliberately coarse.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TeslaTelemetryService {

    /** Tesla accepts at most about a year; renewed when less than {@link #RENEW_BEFORE} is left. */
    static final Duration CONFIG_VALIDITY = Duration.ofDays(330);
    static final Duration RENEW_BEFORE = Duration.ofDays(30);

    /** Signal → interval in seconds. Changes of a value are only sent after this interval at the earliest. */
    static final Map<String, Integer> FIELDS = fields();

    private final TeslaFleetSettingsService settingsService;
    private final TeslaFleetAuthService authService;
    private final TeslaKeyMaterial keyMaterial;
    private final FleetApiClient client;
    private final TeslaVehicleService vehicleService;
    private final TeslaSettingsService teslaSettings;
    private final AuditService auditService;
    private final SystemJobMonitor jobMonitor;
    private final Clock clock;

    /**
     * Sends the telemetry configuration for the chosen car.
     *
     * @throws IllegalStateException when something is missing (shown to the admin as 400)
     * @throws TeslaException        when Tesla refuses
     */
    public TeslaFleetSettingsService.TelemetryRegistration configure() {
        TeslaFleetSettings settings = settingsService.current();
        if (!settings.hasCredentials() || !authService.isConnected()) {
            throw new IllegalStateException("Bitte zuerst mit Tesla verbinden.");
        }
        if (!settings.hasTelemetryHost()) {
            throw new IllegalStateException("Bitte zuerst den Telemetrie-Hostnamen eintragen.");
        }
        keyMaterial.prepare();
        if (!settings.telemetryHostname().equals(keyMaterial.telemetryCertificateHost().orElse(null))) {
            throw new IllegalStateException("Das Telemetrie-Zertifikat passt nicht zum Hostnamen: "
                    + Optional.ofNullable(keyMaterial.lastError()).orElse("bitte erneut speichern."));
        }
        String ca = keyMaterial.telemetryCaPem()
                .orElseThrow(() -> new IllegalStateException("Telemetrie-Zertifikat fehlt noch."));
        String vin = vehicleService.targetVin();
        Instant expires = clock.instant().plus(CONFIG_VALIDITY);

        Map<String, Object> fields = new LinkedHashMap<>();
        FIELDS.forEach((name, interval) -> fields.put(name, Map.of("interval_seconds", interval)));
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("hostname", settings.telemetryHostname());
        config.put("port", settings.telemetryPort());
        config.put("ca", ca);
        config.put("exp", expires.getEpochSecond());
        config.put("prefer_typed", true);
        config.put("fields", fields);
        Map<String, Object> body = Map.of("vins", List.of(vin), "config", config);

        JsonNode response = client.createTelemetryConfig(authService.accessToken(), body);
        if (response.path("updated_vehicles").asInt(0) < 1) {
            throw new TeslaException("Tesla hat die Telemetrie nicht übernommen" + skippedReason(response, vin) + ".");
        }
        String target = settings.telemetryHostname() + ":" + settings.telemetryPort();
        TeslaFleetSettingsService.TelemetryRegistration registration =
                new TeslaFleetSettingsService.TelemetryRegistration(vin, target, expires);
        settingsService.saveTelemetryRegistration(registration);
        auditService.record("tesla.fleet.telemetry", vin + " -> " + target);
        log.info("Tesla telemetry configured for {} -> {}", vin, target);
        return registration;
    }

    /** What the car reports about its telemetry configuration (one billed data request). */
    public JsonNode remoteStatus() {
        if (!authService.isConnected()) {
            throw new IllegalStateException("Bitte zuerst mit Tesla verbinden.");
        }
        return client.telemetryConfig(settingsService.current().region(), authService.accessToken(),
                vehicleService.targetVin());
    }

    /** Daily renewal; does nothing without a configuration or when Tessie is the source. */
    @Scheduled(cron = "${tesla.fleet.telemetry.renew-cron:0 20 4 * * *}")
    public void renewIfNeeded() {
        Optional<TeslaFleetSettingsService.TelemetryRegistration> registration = settingsService.telemetryRegistration();
        if (registration.isEmpty() || teslaSettings.current().source() != TeslaSource.FLEET
                || !authService.isConnected()) {
            jobMonitor.reportInactive("Keine Tesla-Telemetrie eingerichtet");
            return;
        }
        if (clock.instant().plus(RENEW_BEFORE).isBefore(registration.get().expiresAt())) {
            return;
        }
        try {
            configure();
        } catch (Exception ex) {
            log.warn("Tesla telemetry renewal failed: {}", ex.getMessage());
            jobMonitor.reportFailure("Telemetrie nicht erneuert: " + ex.getMessage());
        }
    }

    private static String skippedReason(JsonNode response, String vin) {
        JsonNode skipped = response.path("skipped_vehicles");
        List<String> reasons = new ArrayList<>();
        skipped.propertyNames().iterator().forEachRemaining(reason -> {
            JsonNode vins = skipped.get(reason);
            if (vins.isArray() && vins.size() > 0) {
                reasons.add(describe(reason));
            }
        });
        return reasons.isEmpty() ? "" : " (" + String.join(", ", reasons) + ")";
    }

    private static String describe(String reason) {
        return switch (reason) {
            case "missing_key" -> "Schlüssel ist im Auto noch nicht gekoppelt";
            case "unsupported_hardware" -> "Hardware zu alt";
            case "unsupported_firmware" -> "Software des Autos zu alt";
            case "max_configs" -> "zu viele Telemetrie-Empfänger am Auto";
            default -> reason;
        };
    }

    private static Map<String, Integer> fields() {
        Map<String, Integer> fields = new LinkedHashMap<>();
        fields.put("BatteryLevel", 300);
        fields.put("RatedRange", 300);
        fields.put("ChargeLimitSoc", 60);
        fields.put("DetailedChargeState", 10);
        fields.put("ACChargingPower", 120);
        fields.put("DCChargingPower", 120);
        fields.put("TimeToFullCharge", 300);
        fields.put("ScheduledChargingPending", 60);
        fields.put("ScheduledChargingStartTime", 60);
        fields.put("ChargePortDoorOpen", 5);
        fields.put("Locked", 5);
        fields.put("HvacPower", 10);
        fields.put("DefrostMode", 10);
        fields.put("InsideTemp", 300);
        fields.put("OutsideTemp", 600);
        fields.put("Location", 120);
        fields.put("Gear", 30);
        fields.put("VehicleName", 3600);
        return java.util.Collections.unmodifiableMap(fields);
    }
}
