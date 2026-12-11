package com.household.manager.tesla.fleet;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.household.manager.tesla.TeslaException;
import com.household.manager.tesla.TeslaVehicleAsleepException;
import com.household.manager.tesla.TeslaVehicleSummary;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Thin HTTP client for the Tesla Fleet API and the local signing proxy. Every Fleet API
 * path and response shape lives here; the vehicle state itself is read by
 * {@link com.household.manager.tesla.TessieStateParser} (same shape as Tessie's state).
 *
 * <p>Reads go straight to Tesla. Commands and the telemetry configuration go through the
 * proxy ({@code tesla/vehicle-command}), which signs them with the fleet key; the backend
 * trusts exactly the proxy's own certificate. A rejected token becomes a {@link TeslaException}
 * (502 in the controller), never 401.
 *
 * <p>Every request below HTTP 500 is billed by Tesla, so nothing here retries on its own.
 */
@Component
@Slf4j
public class FleetApiClient {

    /** Vehicle data sections; {@code location_data} is required for the position since firmware 2023.38. */
    static final String VEHICLE_DATA_ENDPOINTS =
            "charge_state;climate_state;drive_state;location_data;vehicle_state;vehicle_config";

    private final TeslaFleetProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient publicClient;
    private final TeslaKeyMaterial keyMaterial;
    private final TeslaFleetUsageService usageService;
    private HttpClient proxyClient;
    private X509Certificate proxyClientCertificate;

    @Autowired
    public FleetApiClient(TeslaFleetProperties properties, ObjectMapper objectMapper, TeslaKeyMaterial keyMaterial,
                          TeslaFleetUsageService usageService) {
        this(properties, objectMapper, keyMaterial, usageService, HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(10))
                .build());
    }

    FleetApiClient(TeslaFleetProperties properties, ObjectMapper objectMapper, TeslaKeyMaterial keyMaterial,
                   TeslaFleetUsageService usageService, HttpClient publicClient) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.keyMaterial = keyMaterial;
        this.usageService = usageService;
        this.publicClient = publicClient;
    }

    // ---- OAuth (not billed) ----

    /** Token endpoint call; {@code form} is sent as {@code application/x-www-form-urlencoded}. */
    public JsonNode token(Map<String, String> form) {
        String body = form.entrySet().stream()
                .map(e -> encode(e.getKey()) + "=" + encode(e.getValue()))
                .collect(Collectors.joining("&"));
        HttpRequest request = HttpRequest.newBuilder(URI.create(properties.getTokenUrl()))
                .timeout(Duration.ofMillis(properties.getReadTimeoutMs()))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> response = send(publicClient, request, "Tesla-Anmeldung");
        JsonNode json = parse(response.body());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            String description = json.path("error_description").asString(json.path("error").asString(""));
            throw new TeslaException("Tesla-Anmeldung abgelehnt (HTTP " + response.statusCode() + ")"
                    + (description.isBlank() ? "." : ": " + description));
        }
        return json;
    }

    // ---- Fleet API, direct ----

    public void registerPartner(TeslaFleetRegion region, String partnerToken, String domain) {
        String body = objectMapper.createObjectNode().put("domain", domain).toString();
        checked(publicClient, request(region.getBaseUrl() + "/api/1/partner_accounts", partnerToken,
                properties.getReadTimeoutMs()).POST(HttpRequest.BodyPublishers.ofString(body)).build(), null);
    }

    public List<TeslaVehicleSummary> listVehicles(TeslaFleetRegion region, String token) {
        JsonNode body = checked(publicClient, request(region.getBaseUrl() + "/api/1/vehicles", token,
                properties.getReadTimeoutMs()).GET().build(), FleetBillingCategory.DATA);
        List<TeslaVehicleSummary> vehicles = new ArrayList<>();
        for (JsonNode item : body.path("response")) {
            String vin = item.path("vin").asString(null);
            if (vin == null || vin.isBlank()) {
                continue;
            }
            String name = item.path("display_name").asString(null);
            vehicles.add(new TeslaVehicleSummary(vin, name == null || name.isBlank() ? null : name));
        }
        return vehicles;
    }

    /**
     * Full state of an awake car ({@code response} object, same shape as Tessie's state).
     *
     * @throws TeslaVehicleAsleepException when the car sleeps (HTTP 408); reading never wakes it
     */
    public JsonNode vehicleData(TeslaFleetRegion region, String token, String vin) {
        String url = vehicleUrl(region, vin) + "/vehicle_data?endpoints=" + encode(VEHICLE_DATA_ENDPOINTS);
        return checked(publicClient, request(url, token, properties.getReadTimeoutMs()).GET().build(),
                FleetBillingCategory.DATA).path("response");
    }

    /**
     * Charging sites near the car (billed as data). Needs an awake car. {@code detail=true} asks
     * for the site details; without it Tesla leaves out the stall counts of the Superchargers.
     *
     * @throws TeslaVehicleAsleepException when the car sleeps (HTTP 408)
     */
    public JsonNode nearbyChargingSites(TeslaFleetRegion region, String token, String vin) {
        return checked(publicClient, request(vehicleUrl(region, vin) + "/nearby_charging_sites?detail=true", token,
                properties.getReadTimeoutMs()).GET().build(), FleetBillingCategory.DATA).path("response");
    }

    /** Online state of the car ({@code online}, {@code asleep}, {@code offline}); does not wake it. */
    public String vehicleState(TeslaFleetRegion region, String token, String vin) {
        JsonNode body = checked(publicClient, request(vehicleUrl(region, vin), token,
                properties.getReadTimeoutMs()).GET().build(), FleetBillingCategory.DATA);
        return body.path("response").path("state").asString(null);
    }

    /** Asks the car to wake up (billed as a wake, the most expensive call). */
    public void wakeUp(TeslaFleetRegion region, String token, String vin) {
        checked(publicClient, request(vehicleUrl(region, vin) + "/wake_up", token, properties.getReadTimeoutMs())
                .POST(HttpRequest.BodyPublishers.noBody()).build(), FleetBillingCategory.WAKE);
    }

    public JsonNode telemetryConfig(TeslaFleetRegion region, String token, String vin) {
        return checked(publicClient, request(vehicleUrl(region, vin) + "/fleet_telemetry_config", token,
                properties.getReadTimeoutMs()).GET().build(), FleetBillingCategory.DATA).path("response");
    }

    /**
     * Unsigned vehicle command straight to the Fleet API (sharing commands such as navigation,
     * which the signing proxy does not handle); {@code body} may be {@code null}.
     *
     * @throws TeslaVehicleAsleepException when the car sleeps
     */
    public JsonNode restCommand(TeslaFleetRegion region, String token, String vin, String name, Map<String, Object> body) {
        String json = body == null ? "{}" : toJson(body);
        return checked(publicClient, request(vehicleUrl(region, vin) + "/command/" + name, token,
                properties.getCommandTimeoutMs()).POST(HttpRequest.BodyPublishers.ofString(json)).build(),
                FleetBillingCategory.COMMAND).path("response");
    }

    // ---- through the signing proxy ----

    /**
     * Signed vehicle command; {@code body} may be {@code null}.
     *
     * @throws TeslaVehicleAsleepException when the car sleeps
     */
    public JsonNode command(String token, String vin, String name, Map<String, Object> body) {
        String url = properties.getProxyUrl() + "/api/1/vehicles/" + encode(vin) + "/command/" + name;
        String json = body == null ? "{}" : toJson(body);
        return checked(proxyClient(), request(url, token, properties.getCommandTimeoutMs())
                .POST(HttpRequest.BodyPublishers.ofString(json)).build(), FleetBillingCategory.COMMAND).path("response");
    }

    /** Sends a telemetry configuration; the proxy signs it with the fleet key (JWS). */
    public JsonNode createTelemetryConfig(String token, Map<String, Object> body) {
        String url = properties.getProxyUrl() + "/api/1/vehicles/fleet_telemetry_config";
        return checked(proxyClient(), request(url, token, properties.getReadTimeoutMs())
                .POST(HttpRequest.BodyPublishers.ofString(toJson(body))).build(), FleetBillingCategory.DATA)
                .path("response");
    }

    // ---- plumbing ----

    private HttpRequest.Builder request(String url, String token, int timeoutMs) {
        return HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMillis(timeoutMs))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json");
    }

    /** Sends the request and counts it as billed in {@code category} ({@code null} = free) unless Tesla answers 5xx. */
    private JsonNode checked(HttpClient client, HttpRequest request, FleetBillingCategory category) {
        HttpResponse<String> response = send(client, request, "Tesla");
        int status = response.statusCode();
        if (category != null && status < 500) {
            usageService.record(category);
        }
        if (status >= 200 && status < 300) {
            return parse(response.body());
        }
        String error = errorText(response.body());
        log.debug("Tesla {} {} -> {} {}", request.method(), request.uri().getPath(), status, error);
        if (indicatesAsleep(status, error)) {
            throw new TeslaVehicleAsleepException("Das Auto schläft.");
        }
        throw switch (status) {
            case 401 -> new TeslaException("Tesla lehnt den Zugang ab – bitte unter Admin → Tesla neu verbinden.");
            case 403 -> new TeslaException("Tesla verweigert den Zugriff" + suffix(error)
                    + " (fehlende Berechtigung oder App nicht freigegeben).");
            case 404 -> new TeslaException("Fahrzeug bei Tesla nicht gefunden" + suffix(error) + ".");
            case 408 -> new TeslaVehicleAsleepException("Das Auto schläft.");
            case 412 -> new TeslaException("Tesla verlangt zuerst die Registrierung bzw. den Schlüssel im Auto"
                    + suffix(error) + ".");
            case 421 -> new TeslaException("Falsche Tesla-Region für dieses Konto" + suffix(error) + ".");
            case 429 -> new TeslaException("Tesla drosselt die Abrufe (zu viele Anfragen).");
            default -> new TeslaException("Tesla antwortet mit HTTP " + status + suffix(error) + ".");
        };
    }

    private HttpResponse<String> send(HttpClient client, HttpRequest request, String what) {
        try {
            return client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException ex) {
            throw new TeslaException(what + " nicht erreichbar: " + ex.getMessage(), ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new TeslaException(what + "-Abruf unterbrochen", ex);
        }
    }

    /** HTTP client that trusts only the proxy's self-signed certificate (rebuilt if it changes). */
    private synchronized HttpClient proxyClient() {
        X509Certificate certificate = keyMaterial.proxyCertificate()
                .orElseThrow(() -> new TeslaException("Signier-Proxy noch nicht eingerichtet (Zertifikat fehlt)."));
        if (proxyClient == null || !certificate.equals(proxyClientCertificate)) {
            proxyClient = HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .connectTimeout(Duration.ofSeconds(10))
                    .sslContext(pinnedContext(certificate))
                    .build();
            proxyClientCertificate = certificate;
        }
        return proxyClient;
    }

    static SSLContext pinnedContext(X509Certificate certificate) {
        try {
            KeyStore store = KeyStore.getInstance(KeyStore.getDefaultType());
            store.load(null, null);
            store.setCertificateEntry("tesla-proxy", certificate);
            TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            factory.init(store);
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, factory.getTrustManagers(), null);
            return context;
        } catch (Exception ex) {
            throw new TeslaException("TLS für den Signier-Proxy nicht einrichtbar: " + ex.getMessage(), ex);
        }
    }

    private String vehicleUrl(TeslaFleetRegion region, String vin) {
        return region.getBaseUrl() + "/api/1/vehicles/" + encode(vin);
    }

    private JsonNode parse(String body) {
        try {
            return body == null || body.isBlank() ? objectMapper.createObjectNode() : objectMapper.readTree(body);
        } catch (JacksonException ex) {
            throw new TeslaException("Tesla-Antwort nicht lesbar", ex);
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException ex) {
            throw new TeslaException("Anfrage nicht serialisierbar", ex);
        }
    }

    /**
     * The Fleet API answers 408 for a sleeping car, but the signing proxy reports the same as
     * HTTP 500 with "vehicle unavailable: vehicle is offline or asleep". Both mean "wake and retry".
     */
    static boolean indicatesAsleep(int status, String error) {
        if (status == 408) {
            return true;
        }
        String text = error == null ? "" : error.toLowerCase(java.util.Locale.ROOT);
        return text.contains("offline or asleep") || text.contains("vehicle unavailable");
    }

    private String errorText(String body) {
        try {
            JsonNode json = objectMapper.readTree(body == null ? "" : body);
            if (json == null) {
                return "";
            }
            String error = json.path("error").asString("");
            String description = json.path("error_description").asString("");
            return (error + (description.isBlank() ? "" : " " + description)).trim();
        } catch (JacksonException ex) {
            return "";
        }
    }

    private static String suffix(String error) {
        return error == null || error.isBlank() ? "" : ": " + error;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
