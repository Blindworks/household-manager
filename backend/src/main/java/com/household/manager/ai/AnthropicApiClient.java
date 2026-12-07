package com.household.manager.ai;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.boot.restclient.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * HTTP-Client fuer die Anthropic Messages API (Tool-Use), geteilt von Telegram-Bot und Hausverstand.
 *
 * <p>Read-Timeout einheitlich 45 s je Aufruf, fuer beide Nutzer: der Hausverstand prueft sein Zeitbudget
 * nur zwischen den Aufrufen, ein einzelner Aufruf darf es also hoechstens um diese Spanne ueberziehen. Der
 * manuelle Lauf ({@code POST /v1/agent/runs}) haelt dabei den Request-Thread; nginx gibt dieser Route deshalb
 * einen eigenen, laengeren {@code proxy_read_timeout} (150 s, {@code frontend/nginx.conf}).
 */
@Component
public class AnthropicApiClient {

    private static final String API_VERSION = "2023-06-01";
    static final Duration READ_TIMEOUT = Duration.ofSeconds(45);

    private final AiProperties properties;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper = JsonMapper.builderWithJackson2Defaults().build();

    public AnthropicApiClient(AiProperties properties, RestTemplateBuilder builder) {
        this.properties = properties;
        this.restTemplate = builder
                .connectTimeout(Duration.ofMillis(properties.getHttpTimeoutMs()))
                .readTimeout(READ_TIMEOUT)
                .build();
    }

    public AnthropicResponse createMessage(AnthropicRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", request.model());
        body.put("max_tokens", request.maxTokens());
        body.put("system", request.system());
        body.put("messages", request.messages());
        if (request.tools() != null && !request.tools().isEmpty()) {
            body.put("tools", request.tools());
        }

        if (request.effort() != null) {
            body.put("output_config", Map.of("effort", request.effort()));
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("x-api-key", properties.getAnthropicApiKey());
        headers.set("anthropic-version", API_VERSION);

        try {
            JsonNode root = restTemplate.postForObject(
                    properties.getAnthropicBaseUrl() + "/v1/messages",
                    new HttpEntity<>(body, headers), JsonNode.class);
            if (root == null) {
                throw new AiException("Claude API lieferte keine Antwort", null);
            }
            List<Map<String, Object>> content = objectMapper.convertValue(
                    root.path("content"), new TypeReference<>() {
                    });
            JsonNode usage = root.path("usage");
            return new AnthropicResponse(root.path("stop_reason").asString(), content,
                    usage.path("input_tokens").asInt(0), usage.path("output_tokens").asInt(0),
                    usage.path("cache_read_input_tokens").asInt(0),
                    usage.path("cache_creation_input_tokens").asInt(0));
        } catch (RestClientException ex) {
            throw new AiException("Claude API-Aufruf fehlgeschlagen: " + ex.getMessage(), ex);
        }
    }

    /** Nur fuer Tests (MockRestServiceServer). */
    RestTemplate restTemplate() {
        return restTemplate;
    }
}
