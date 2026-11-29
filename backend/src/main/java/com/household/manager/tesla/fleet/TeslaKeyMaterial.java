package com.household.manager.tesla.fleet;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Keys and certificates of the direct Tesla connection, kept in the database (so a lost volume
 * or a redeploy never changes them) and written as files into the volume shared with the
 * signing proxy and the telemetry server.
 *
 * <ul>
 *   <li>fleet key (EC P-256): signs commands in the proxy; its public half is published under
 *       {@code /.well-known/appspecific/com.tesla.3p.public-key.pem} and paired with the car.
 *       It must never change once paired.</li>
 *   <li>proxy TLS certificate (self-signed for {@code tesla-proxy}); the backend trusts exactly
 *       this certificate.</li>
 *   <li>telemetry CA and server certificate for the public telemetry host name; the CA goes to
 *       the car in the telemetry configuration. Reissued when the host name changes.</li>
 *   <li>{@value #TELEMETRY_CONFIG} for the telemetry server (MQTT credentials from the
 *       environment).</li>
 * </ul>
 *
 * <p>Never throws: a failure is logged and shown on the admin page.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TeslaKeyMaterial {

    public static final String FLEET_KEY = "fleet-key.pem";
    public static final String PROXY_CERT = "proxy-tls.crt";
    public static final String PROXY_KEY = "proxy-tls.key";
    public static final String TELEMETRY_CERT = "telemetry-tls.crt";
    public static final String TELEMETRY_KEY = "telemetry-tls.key";
    public static final String TELEMETRY_CONFIG = "fleet-telemetry.json";
    /** Mount point of the volume inside the telemetry container (see docker-compose.yml). */
    static final String TELEMETRY_MOUNT = "/etc/fleet-telemetry";
    /** Placeholder host name until the user enters the real one. */
    static final String PLACEHOLDER_HOST = "tesla-telemetry.invalid";

    private static final Duration CERT_VALIDITY = Duration.ofDays(3650);

    private final TeslaFleetSettingsService settingsService;
    private final TeslaFleetProperties properties;
    private final ObjectMapper objectMapper;

    private volatile String lastError;
    private volatile boolean filesWritten;

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        prepare();
    }

    /** Creates missing material and (re)writes all files. Called at startup and after settings changes. */
    public synchronized void prepare() {
        try {
            Map<String, String> created = new HashMap<>();
            PrivateKey fleetKey = ensureFleetKey(created);
            ensureProxyCertificate(created);
            ensureTelemetryCertificates(created);
            if (!created.isEmpty()) {
                settingsService.putAll(created);
                log.info("Tesla key material created: {}", created.keySet());
            }
            writeFiles(fleetKey);
            filesWritten = true;
            lastError = null;
        } catch (Exception ex) {
            lastError = ex.getMessage();
            log.warn("Tesla key material not prepared: {}", ex.getMessage());
        }
    }

    /** Public half of the fleet key as PEM; empty until it exists. */
    public Optional<String> publicKeyPem() {
        return settingsService.value(TeslaFleetSettingsService.KEY_FLEET_PRIVATE_KEY)
                .map(TeslaPem::parsePrivateKey)
                .map(TeslaPem::publicKeyOf)
                .map(TeslaPem::publicKeyPem);
    }

    /** The proxy's certificate, the only one the backend accepts on that connection. */
    public Optional<X509Certificate> proxyCertificate() {
        return settingsService.value(TeslaFleetSettingsService.KEY_PROXY_TLS_CERT).map(TeslaPem::parseCertificate);
    }

    /** CA the car checks the telemetry server against (part of the telemetry configuration). */
    public Optional<String> telemetryCaPem() {
        return settingsService.value(TeslaFleetSettingsService.KEY_TELEMETRY_CA_CERT);
    }

    /** Host name the current telemetry server certificate was issued for. */
    public Optional<String> telemetryCertificateHost() {
        return settingsService.value(TeslaFleetSettingsService.KEY_TELEMETRY_SERVER_HOST);
    }

    public boolean isReady() {
        return filesWritten && lastError == null;
    }

    public String lastError() {
        return lastError;
    }

    private PrivateKey ensureFleetKey(Map<String, String> created) {
        Optional<String> stored = settingsService.value(TeslaFleetSettingsService.KEY_FLEET_PRIVATE_KEY);
        if (stored.isPresent()) {
            return TeslaPem.parsePrivateKey(stored.get());
        }
        KeyPair keys = TeslaPem.generateKeyPair();
        created.put(TeslaFleetSettingsService.KEY_FLEET_PRIVATE_KEY, TeslaPem.privateKeyPem(keys.getPrivate()));
        return keys.getPrivate();
    }

    private void ensureProxyCertificate(Map<String, String> created) {
        if (settingsService.value(TeslaFleetSettingsService.KEY_PROXY_TLS_CERT).isPresent()
                && settingsService.value(TeslaFleetSettingsService.KEY_PROXY_TLS_KEY).isPresent()) {
            return;
        }
        KeyPair keys = TeslaPem.generateKeyPair();
        X509Certificate cert = TeslaPem.serverCertificate(keys, properties.getProxyHost(), null,
                keys.getPrivate(), CERT_VALIDITY);
        created.put(TeslaFleetSettingsService.KEY_PROXY_TLS_CERT, TeslaPem.certificatePem(cert));
        created.put(TeslaFleetSettingsService.KEY_PROXY_TLS_KEY, TeslaPem.privateKeyPem(keys.getPrivate()));
    }

    private void ensureTelemetryCertificates(Map<String, String> created) {
        Optional<String> caCertPem = settingsService.value(TeslaFleetSettingsService.KEY_TELEMETRY_CA_CERT);
        Optional<String> caKeyPem = settingsService.value(TeslaFleetSettingsService.KEY_TELEMETRY_CA_KEY);
        X509Certificate caCert;
        PrivateKey caKey;
        boolean newCa = caCertPem.isEmpty() || caKeyPem.isEmpty();
        if (newCa) {
            KeyPair caKeys = TeslaPem.generateKeyPair();
            caCert = TeslaPem.caCertificate(caKeys, "Household Manager Tesla Telemetry CA", CERT_VALIDITY);
            caKey = caKeys.getPrivate();
            created.put(TeslaFleetSettingsService.KEY_TELEMETRY_CA_CERT, TeslaPem.certificatePem(caCert));
            created.put(TeslaFleetSettingsService.KEY_TELEMETRY_CA_KEY, TeslaPem.privateKeyPem(caKey));
        } else {
            caCert = TeslaPem.parseCertificate(caCertPem.get());
            caKey = TeslaPem.parsePrivateKey(caKeyPem.get());
        }
        String host = Optional.ofNullable(settingsService.current().telemetryHostname()).orElse(PLACEHOLDER_HOST);
        boolean sameHost = settingsService.value(TeslaFleetSettingsService.KEY_TELEMETRY_SERVER_HOST)
                .map(host::equals).orElse(false);
        if (!newCa && sameHost && settingsService.value(TeslaFleetSettingsService.KEY_TELEMETRY_SERVER_CERT).isPresent()
                && settingsService.value(TeslaFleetSettingsService.KEY_TELEMETRY_SERVER_KEY).isPresent()) {
            return;
        }
        KeyPair serverKeys = TeslaPem.generateKeyPair();
        X509Certificate serverCert = TeslaPem.serverCertificate(serverKeys, host, caCert, caKey, CERT_VALIDITY);
        created.put(TeslaFleetSettingsService.KEY_TELEMETRY_SERVER_CERT, TeslaPem.certificatePem(serverCert));
        created.put(TeslaFleetSettingsService.KEY_TELEMETRY_SERVER_KEY, TeslaPem.privateKeyPem(serverKeys.getPrivate()));
        created.put(TeslaFleetSettingsService.KEY_TELEMETRY_SERVER_HOST, host);
    }

    private void writeFiles(PrivateKey fleetKey) throws IOException {
        Path dir = Path.of(properties.getDataDir());
        Files.createDirectories(dir);
        write(dir.resolve(FLEET_KEY), TeslaPem.privateKeyPem(fleetKey));
        write(dir.resolve(PROXY_CERT), required(TeslaFleetSettingsService.KEY_PROXY_TLS_CERT));
        write(dir.resolve(PROXY_KEY), required(TeslaFleetSettingsService.KEY_PROXY_TLS_KEY));
        write(dir.resolve(TELEMETRY_CERT), required(TeslaFleetSettingsService.KEY_TELEMETRY_SERVER_CERT));
        write(dir.resolve(TELEMETRY_KEY), required(TeslaFleetSettingsService.KEY_TELEMETRY_SERVER_KEY));
        write(dir.resolve(TELEMETRY_CONFIG), telemetryServerConfig());
    }

    /** Configuration file of the tesla/fleet-telemetry container: mTLS in, MQTT out. */
    String telemetryServerConfig() throws IOException {
        TeslaFleetProperties.Telemetry telemetry = properties.getTelemetry();
        ObjectNode root = objectMapper.createObjectNode();
        root.put("host", "0.0.0.0");
        root.put("port", telemetry.getInternalPort());
        root.put("log_level", "info");
        root.put("json_log_enable", true);
        root.put("namespace", "tesla_telemetry");
        root.put("reliable_ack", false);
        ObjectNode rateLimit = root.putObject("rate_limit");
        rateLimit.put("enabled", true);
        rateLimit.put("message_interval_time", 30);
        rateLimit.put("message_limit", 1000);
        ObjectNode records = root.putObject("records");
        records.putArray("V").add("mqtt");
        records.putArray("connectivity").add("mqtt");
        records.putArray("alerts").add("logger");
        records.putArray("errors").add("logger");
        ObjectNode tls = root.putObject("tls");
        tls.put("server_cert", TELEMETRY_MOUNT + "/" + TELEMETRY_CERT);
        tls.put("server_key", TELEMETRY_MOUNT + "/" + TELEMETRY_KEY);
        ObjectNode mqtt = root.putObject("mqtt");
        mqtt.put("broker", "tcp://" + telemetry.getMqttHost() + ":" + telemetry.getMqttPort());
        mqtt.put("client_id", "tesla-fleet-telemetry");
        mqtt.put("username", telemetry.getMqttUsername());
        mqtt.put("password", telemetry.getMqttPassword());
        mqtt.put("topic_base", telemetry.getTopicBase());
        mqtt.put("qos", 1);
        mqtt.put("retained", false);
        mqtt.put("connect_timeout_ms", 30000);
        mqtt.put("publish_timeout_ms", 2500);
        mqtt.put("disconnect_timeout_ms", 250);
        mqtt.put("connect_retry_interval_ms", 10000);
        mqtt.put("keep_alive_seconds", 30);
        return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(root);
    }

    private String required(String key) {
        return settingsService.value(key).orElseThrow(() -> new IllegalStateException(key + " missing"));
    }

    /**
     * Atomic write, readable for the containers' non-root user (the volume is shared only
     * with the proxy and the telemetry server).
     */
    private static void write(Path target, String content) throws IOException {
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        Files.writeString(tmp, content, StandardCharsets.UTF_8);
        try {
            Files.setPosixFilePermissions(tmp, PosixFilePermissions.fromString("rw-r--r--"));
        } catch (UnsupportedOperationException ignored) {
            // non-POSIX file system (local development on Windows)
        }
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
