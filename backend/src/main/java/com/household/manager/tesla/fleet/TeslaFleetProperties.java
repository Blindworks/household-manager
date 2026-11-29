package com.household.manager.tesla.fleet;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Infrastructure settings of the direct Tesla connection (container names, paths, endpoints).
 * Everything the user decides (client id, domain, telemetry host) lives in the database
 * ({@link TeslaFleetSettingsService}).
 */
@Configuration
@ConfigurationProperties(prefix = "tesla.fleet")
@Data
public class TeslaFleetProperties {

    /** Shared volume with the signing proxy and the telemetry server; the backend writes keys and config there. */
    private String dataDir = "/data/tesla";
    /** Signing proxy (tesla/vehicle-command), only reachable inside the Docker network. */
    private String proxyUrl = "https://tesla-proxy:4443";
    /** Host name in the proxy's TLS certificate; must match {@link #proxyUrl}. */
    private String proxyHost = "tesla-proxy";
    private String authorizeUrl = "https://auth.tesla.com/oauth2/v3/authorize";
    private String tokenUrl = "https://fleet-auth.prd.vn.cloud.tesla.com/oauth2/v3/token";
    private int readTimeoutMs = 20000;
    /** Commands may include a wake-up; below the nginx limit of 60 s. */
    private int commandTimeoutMs = 45000;
    /** How long a command waits for a sleeping car to come online. */
    private int wakeTimeoutMs = 30000;

    private final Telemetry telemetry = new Telemetry();

    @Data
    public static class Telemetry {
        /** Deploy switch for the MQTT listener. */
        private boolean enabled = true;
        /** Port inside the fleet-telemetry container (the router forwards the external port to it). */
        private int internalPort = 8443;
        /** MQTT topic prefix the telemetry server publishes under ({@code <base>/<vin>/v/<field>}). */
        private String topicBase = "tesla";
        private String mqttHost = "mosquitto";
        private int mqttPort = 1883;
        private String mqttUsername = "household";
        private String mqttPassword = "";
        private String mqttClientId = "household-manager-tesla";
        /** Signals arriving within this window are merged into one state update. */
        private long flushDelayMs = 2000;
    }
}
