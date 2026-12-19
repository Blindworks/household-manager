package com.household.manager.tesla.fuel;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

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
import java.util.Locale;

/**
 * Reads the current E10 prices of the stations around a position from Tankerkönig
 * ({@code creativecommons.tankerkoenig.de/json/list.php}, data of the Markttransparenzstelle für Kraftstoffe,
 * CC BY 4.0, free API key). The only place with Tankerkönig paths and field names. HTTP/1.1 forced. The key is
 * part of the URL, so neither the URL nor the response body ever goes into an exception message.
 */
@Component
public class TankerkoenigClient {

    /** One station; {@code price} {@code null} = no E10 price reported. */
    public record Station(String name, String brand, Double price, boolean open, Double distanceKm) {
    }

    private final ObjectMapper mapper;
    private final String baseUrl;
    private final Duration timeout;
    private final HttpClient httpClient;

    public TankerkoenigClient(ObjectMapper mapper,
                              @Value("${fuel.tankerkoenig.base-url:https://creativecommons.tankerkoenig.de/json}") String baseUrl,
                              @Value("${fuel.tankerkoenig.timeout-ms:15000}") long timeoutMs) {
        this.mapper = mapper;
        this.baseUrl = baseUrl;
        this.timeout = Duration.ofMillis(timeoutMs);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .version(HttpClient.Version.HTTP_1_1)
                .build();
    }

    public List<Station> e10Stations(double latitude, double longitude, double radiusKm, String apiKey)
            throws IOException, InterruptedException {
        URI uri = URI.create(String.format(Locale.ROOT, "%s/list.php?lat=%.5f&lng=%.5f&rad=%.1f&sort=dist&type=e10&apikey=%s",
                baseUrl, latitude, longitude, radiusKm, URLEncoder.encode(apiKey, StandardCharsets.UTF_8)));
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(timeout)
                .header("Accept", "application/json")
                .GET()
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("Tankerkönig antwortet mit HTTP " + response.statusCode());
        }
        return parse(mapper.readTree(response.body()));
    }

    /** Parses a {@code list.php} answer; {@code ok: false} throws with Tankerkönig's message. */
    static List<Station> parse(JsonNode root) throws IOException {
        if (!root.path("ok").asBoolean(false)) {
            String message = root.path("message").asString("");
            throw new IOException("Tankerkönig: " + (message.isBlank() ? "Anfrage abgelehnt" : message));
        }
        List<Station> stations = new ArrayList<>();
        for (JsonNode s : root.path("stations")) {
            JsonNode price = s.path("price");
            stations.add(new Station(s.path("name").asString(""), s.path("brand").asString(""),
                    price.isNumber() ? price.asDouble() : null, s.path("isOpen").asBoolean(false),
                    s.path("dist").isNumber() ? s.path("dist").asDouble() : null));
        }
        return stations;
    }
}
