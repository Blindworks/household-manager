package com.household.manager.tesla.weather;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

/**
 * Reads hourly DWD weather for a position from Bright Sky ({@code api.brightsky.dev/weather}, free, no key):
 * observations of the nearest station for the past hour, MOSMIX forecast for the next two days. Bright Sky
 * picks the nearest station itself, so this works wherever the car is (Germany only). HTTP/1.1 forced,
 * gzip decoded by hand like the rain radar client.
 */
@Component
public class BrightSkyWeatherClient {

    static final Duration LOOK_BACK = Duration.ofHours(1);
    static final Duration LOOK_AHEAD = Duration.ofHours(48);

    private final ObjectMapper mapper;
    private final String baseUrl;
    private final Duration timeout;
    private final HttpClient httpClient;

    public BrightSkyWeatherClient(ObjectMapper mapper,
                                  @Value("${tesla.weather.base-url:https://api.brightsky.dev/weather}") String baseUrl,
                                  @Value("${tesla.weather.timeout-ms:15000}") long timeoutMs) {
        this.mapper = mapper;
        this.baseUrl = baseUrl;
        this.timeout = Duration.ofMillis(timeoutMs);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .version(HttpClient.Version.HTTP_1_1)
                .build();
    }

    public TeslaWeatherSnapshot fetch(double latitude, double longitude, Instant now)
            throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(buildUri(latitude, longitude, now))
                .timeout(timeout)
                .header("Accept", "application/json")
                .header("Accept-Encoding", "gzip")
                .GET()
                .build();
        HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream body = decode(response)) {
            if (response.statusCode() != 200) {
                throw new IOException("Bright Sky antwortet mit HTTP " + response.statusCode());
            }
            return BrightSkyWeatherParser.parse(mapper.readTree(body), latitude, longitude, now);
        }
    }

    URI buildUri(double latitude, double longitude, Instant now) {
        Instant from = now.minus(LOOK_BACK).truncatedTo(ChronoUnit.HOURS);
        Instant to = now.plus(LOOK_AHEAD).truncatedTo(ChronoUnit.HOURS);
        return URI.create(String.format(Locale.ROOT, "%s?lat=%.4f&lon=%.4f&date=%s&last_date=%s&tz=%s",
                baseUrl, latitude, longitude, from, to, URLEncoder.encode("Europe/Berlin", StandardCharsets.UTF_8)));
    }

    private static InputStream decode(HttpResponse<InputStream> response) throws IOException {
        boolean gzip = response.headers().firstValue("Content-Encoding")
                .map(v -> v.toLowerCase(Locale.ROOT).contains("gzip"))
                .orElse(false);
        return gzip ? new GZIPInputStream(response.body()) : response.body();
    }
}
