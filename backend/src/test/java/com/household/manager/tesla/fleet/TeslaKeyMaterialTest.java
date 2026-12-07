package com.household.manager.tesla.fleet;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.cert.X509Certificate;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TeslaKeyMaterialTest {

    @TempDir
    Path dir;

    private final Map<String, String> stored = new HashMap<>();
    private final TeslaFleetSettingsService settings = mock(TeslaFleetSettingsService.class);
    private final TeslaFleetProperties properties = new TeslaFleetProperties();
    private TeslaKeyMaterial keyMaterial;
    private String telemetryHost = "car.example.org";

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        properties.setDataDir(dir.toString());
        properties.getTelemetry().setMqttPassword("secret");
        when(settings.value(anyString())).thenAnswer(inv -> Optional.ofNullable(stored.get(inv.getArgument(0))));
        doAnswer(inv -> {
            stored.putAll((Map<String, String>) inv.getArgument(0));
            return null;
        }).when(settings).putAll(anyMap());
        doAnswer(inv -> {
            stored.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(settings).put(anyString(), any());
        when(settings.current()).thenAnswer(inv -> new TeslaFleetSettings("id", "secret", TeslaFleetRegion.EU,
                "home.example.org", telemetryHost, 8444));
        keyMaterial = new TeslaKeyMaterial(settings, properties, new JsonMapper());
    }

    @Test
    void erzeugtSchluesselZertifikateUndDateien() throws Exception {
        keyMaterial.prepare();

        assertThat(keyMaterial.lastError()).isNull();
        assertThat(keyMaterial.isReady()).isTrue();
        assertThat(keyMaterial.publicKeyPem()).hasValueSatisfying(pem -> assertThat(pem).contains("PUBLIC KEY"));
        assertThat(keyMaterial.telemetryCertificateHost()).contains("car.example.org");
        for (String file : new String[]{TeslaKeyMaterial.FLEET_KEY, TeslaKeyMaterial.PROXY_CERT,
                TeslaKeyMaterial.PROXY_KEY, TeslaKeyMaterial.TELEMETRY_CERT, TeslaKeyMaterial.TELEMETRY_KEY,
                TeslaKeyMaterial.TELEMETRY_CONFIG}) {
            assertThat(dir.resolve(file)).exists();
        }
        JsonNode config = new JsonMapper().readTree(Files.readString(dir.resolve(TeslaKeyMaterial.TELEMETRY_CONFIG)));
        assertThat(config.path("records").path("V").get(0).asString()).isEqualTo("mqtt");
        assertThat(config.path("mqtt").path("password").asString()).isEqualTo("secret");
    }

    @Test
    void schluesselBleibtBeimZweitenLaufGleichZertifikatFolgtDemHost() {
        keyMaterial.prepare();
        String publicKey = keyMaterial.publicKeyPem().orElseThrow();

        telemetryHost = "other.example.org";
        keyMaterial.prepare();

        assertThat(keyMaterial.publicKeyPem()).contains(publicKey);
        assertThat(keyMaterial.telemetryCertificateHost()).contains("other.example.org");
        X509Certificate proxy = keyMaterial.proxyCertificate().orElseThrow();
        assertThat(proxy.getSubjectX500Principal().getName()).contains("tesla-proxy");
    }
}
