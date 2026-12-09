package com.household.manager.tesla.navigation;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Address search for the "send destination" card via Photon ({@code photon.komoot.io}, OpenStreetMap
 * data, free, no key, built for search-as-you-type — unlike Nominatim, whose usage policy forbids
 * autocomplete). The only place that knows Photon's URL and field names. HTTP/1.1 forced.
 */
@Component
public class PhotonGeocodingClient {

    static final int LIMIT = 6;

    private final ObjectMapper mapper;
    private final String baseUrl;
    private final Duration timeout;
    private final HttpClient httpClient;

    public PhotonGeocodingClient(ObjectMapper mapper,
                                 @Value("${tesla.geocoding.base-url:https://photon.komoot.io/api/}") String baseUrl,
                                 @Value("${tesla.geocoding.timeout-ms:5000}") long timeoutMs) {
        this.mapper = mapper;
        this.baseUrl = baseUrl;
        this.timeout = Duration.ofMillis(timeoutMs);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .version(HttpClient.Version.HTTP_1_1)
                .build();
    }

    /** Address at a position (Photon {@code /reverse}), empty when Photon knows none there. */
    public Optional<String> reverse(double latitude, double longitude) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(buildReverseUri(latitude, longitude))
                .timeout(timeout)
                .header("Accept", "application/json")
                .header("User-Agent", "HouseholdManager/1.0")
                .GET()
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) {
            throw new IOException("Adresssuche antwortet mit HTTP " + response.statusCode());
        }
        return parse(mapper.readTree(response.body())).stream().findFirst().map(AddressSuggestion::label);
    }

    /** The reverse endpoint sits next to the search endpoint: {@code …/api/} becomes {@code …/reverse}. */
    URI buildReverseUri(double latitude, double longitude) {
        String base = baseUrl.replaceAll("/api/?$", "/reverse");
        return URI.create(String.format(Locale.ROOT, "%s?lat=%.5f&lon=%.5f&lang=de&limit=1", base, latitude, longitude));
    }

    /** Suggestions for {@code query}, ranked near {@code biasLat}/{@code biasLon} when given. */
    public List<AddressSuggestion> search(String query, Double biasLat, Double biasLon)
            throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(buildUri(query, biasLat, biasLon))
                .timeout(timeout)
                .header("Accept", "application/json")
                .header("User-Agent", "HouseholdManager/1.0")
                .GET()
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) {
            throw new IOException("Adresssuche antwortet mit HTTP " + response.statusCode());
        }
        return parse(mapper.readTree(response.body()));
    }

    URI buildUri(String query, Double biasLat, Double biasLon) {
        StringBuilder uri = new StringBuilder(baseUrl)
                .append("?q=").append(URLEncoder.encode(query, StandardCharsets.UTF_8))
                .append("&lang=de&limit=").append(LIMIT);
        if (biasLat != null && biasLon != null) {
            uri.append(String.format(Locale.ROOT, "&lat=%.4f&lon=%.4f", biasLat, biasLon));
        }
        return URI.create(uri.toString());
    }

    /** Parses Photon's GeoJSON answer; features without a position or label are dropped, duplicates merged. */
    static List<AddressSuggestion> parse(JsonNode root) {
        List<AddressSuggestion> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (JsonNode feature : root.path("features")) {
            JsonNode coordinates = feature.path("geometry").path("coordinates");
            if (!coordinates.isArray() || coordinates.size() < 2
                    || !coordinates.get(0).isNumber() || !coordinates.get(1).isNumber()) {
                continue;
            }
            String label = label(feature.path("properties"));
            if (label.isEmpty() || !seen.add(label)) {
                continue;
            }
            result.add(new AddressSuggestion(label, coordinates.get(1).asDouble(), coordinates.get(0).asDouble()));
        }
        return result;
    }

    /** "Name, Street 1, 61118 City" — parts that are missing or repeat the street are left out. */
    static String label(JsonNode properties) {
        String name = text(properties, "name");
        String street = text(properties, "street");
        String houseNumber = text(properties, "housenumber");
        String postcode = text(properties, "postcode");
        String city = text(properties, "city");
        if (city.isEmpty()) {
            city = text(properties, "town");
        }
        if (city.isEmpty()) {
            city = text(properties, "village");
        }
        List<String> parts = new ArrayList<>();
        if (!name.isEmpty() && !name.equals(street) && !name.equals(city)) {
            parts.add(name);
        }
        if (!street.isEmpty()) {
            parts.add((street + " " + houseNumber).trim());
        }
        String cityLine = (postcode + " " + city).trim();
        if (!cityLine.isEmpty()) {
            parts.add(cityLine);
        }
        if (parts.isEmpty() && !name.isEmpty()) {
            parts.add(name);
        }
        String country = text(properties, "country");
        if (!country.isEmpty() && !"Deutschland".equals(country) && !"Germany".equals(country)) {
            parts.add(country);
        }
        return String.join(", ", parts).trim();
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isString() ? value.asString().trim() : "";
    }
}
