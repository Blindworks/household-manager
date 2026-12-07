package com.household.manager.tesla;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Dünner HTTP-Client für die Tessie-API ({@code https://api.tessie.com}, Bearer-Token).
 * Alle Tessie-Spezifika (Pfade, Antwortformen) stehen hier und im {@link TessieStateParser}.
 *
 * <p>Ein abgelehnter Token wird zu einer {@link TeslaException} (502 im Controller),
 * nie zu 401 — sonst würfe der Auth-Interceptor des Frontends aus der Haushalts-Session.
 */
@Component
@Slf4j
public class TessieApiClient {

    private final TeslaProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Autowired
    public TessieApiClient(TeslaProperties properties, ObjectMapper objectMapper) {
        this(properties, objectMapper, HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(10))
                .build());
    }

    TessieApiClient(TeslaProperties properties, ObjectMapper objectMapper, HttpClient httpClient) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
    }

    /** Fahrzeuge des Kontos, je mit dem zuletzt bekannten Zustand. */
    public List<TeslaVehicleSummary> listVehicles(String token) {
        JsonNode body = get(token, "/vehicles");
        List<TeslaVehicleSummary> vehicles = new ArrayList<>();
        for (JsonNode item : body.path("results")) {
            String vin = item.path("vin").asString(null);
            if (vin == null || vin.isBlank()) {
                continue;
            }
            String name = item.path("last_state").path("display_name").asString(null);
            vehicles.add(new TeslaVehicleSummary(vin, name == null || name.isBlank() ? null : name));
        }
        return vehicles;
    }

    /**
     * Zustand eines Fahrzeugs aus dem Tessie-Cache. Weckt das Auto nicht auf; Tessie
     * hält den Stand selbst aktuell.
     */
    public TeslaVehicleSnapshot getState(String token, String vin) {
        return TessieStateParser.parse(get(token, "/" + encode(vin) + "/state"), vin);
    }

    /** Führt einen Befehl aus und wartet, bis das Auto ihn bestätigt (weckt es bei Bedarf). */
    public void sendCommand(String token, String vin, TeslaCommand command, Integer value) {
        URI uri = URI.create(properties.getBaseUrl() + "/" + encode(vin) + "/command/" + command.getPath()
                + "?wait_for_completion=true" + commandParameters(command, value));
        HttpRequest request = authorized(token, uri, properties.getCommandTimeoutMs())
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        JsonNode body = send(request);
        if (!body.path("result").asBoolean(false)) {
            String reason = body.path("reason").asString(body.path("error").asString(""));
            throw new TeslaException("Das Auto hat „" + command.getLabel() + "“ nicht ausgeführt"
                    + (reason.isBlank() ? "." : ": " + reason));
        }
    }

    /**
     * Shares a destination to the car's navigation (Tessie {@code share}: address or "lat,lon").
     * Parameter names from Tessie's API reference, never run against a real account.
     */
    public void share(String token, String vin, TeslaDestination destination) {
        URI uri = URI.create(properties.getBaseUrl() + "/" + encode(vin) + "/command/share"
                + "?wait_for_completion=true&value=" + encode(destination.shareText()) + "&locale=de-DE");
        HttpRequest request = authorized(token, uri, properties.getCommandTimeoutMs())
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        JsonNode body = send(request);
        if (!body.path("result").asBoolean(false)) {
            String reason = body.path("reason").asString(body.path("error").asString(""));
            throw new TeslaException("Das Auto hat das Ziel nicht übernommen"
                    + (reason.isBlank() ? "." : ": " + reason));
        }
    }

    /**
     * Wakes the car (Tessie {@code POST /{vin}/wake}) and waits until it is awake. Endpoint
     * from Tessie's API reference, never run against a real account.
     */
    public void wake(String token, String vin) {
        URI uri = URI.create(properties.getBaseUrl() + "/" + encode(vin) + "/wake");
        HttpRequest request = authorized(token, uri, properties.getCommandTimeoutMs())
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        JsonNode body = send(request);
        if (!body.path("result").asBoolean(false)) {
            throw new TeslaException("Das Auto ist nicht aufgewacht.");
        }
    }

    /** Query parameters of Tessie's value commands (names from Tessie's API reference, not verified live). */
    static String commandParameters(TeslaCommand command, Integer value) {
        return switch (command) {
            case SET_CHARGE_LIMIT -> "&percent=" + value;
            case SET_CHARGING_AMPS -> "&amps=" + value;
            case SET_SCHEDULED_CHARGING -> "&enable=true&time=" + value;
            case CANCEL_SCHEDULED_CHARGING -> "&enable=false&time=0";
            default -> "";
        };
    }

    private JsonNode get(String token, String path) {
        HttpRequest request = authorized(token, URI.create(properties.getBaseUrl() + path),
                properties.getReadTimeoutMs()).GET().build();
        return send(request);
    }

    private HttpRequest.Builder authorized(String token, URI uri, int timeoutMs) {
        return HttpRequest.newBuilder(uri)
                .timeout(Duration.ofMillis(timeoutMs))
                .header("Authorization", "Bearer " + token)
                .header("Accept", "application/json");
    }

    private JsonNode send(HttpRequest request) {
        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException ex) {
            throw new TeslaException("Tessie nicht erreichbar: " + ex.getMessage(), ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new TeslaException("Tessie-Abruf unterbrochen", ex);
        }
        int status = response.statusCode();
        if (status == 401 || status == 403) {
            throw new TeslaException("Tessie lehnt den Token ab – bitte unter Admin → Tesla prüfen.");
        }
        if (status == 404) {
            throw new TeslaException("Fahrzeug bei Tessie nicht gefunden.");
        }
        if (status == 429) {
            throw new TeslaException("Tessie drosselt die Abrufe (zu viele Anfragen).");
        }
        if (status < 200 || status >= 300) {
            throw new TeslaException("Tessie antwortet mit HTTP " + status + ".");
        }
        try {
            return objectMapper.readTree(response.body());
        } catch (JacksonException ex) {
            throw new TeslaException("Tessie-Antwort nicht lesbar", ex);
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
