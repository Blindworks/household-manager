package com.household.manager.mcp;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Minimal, stateless MCP server (JSON-RPC 2.0 over Streamable HTTP, plain JSON
 * responses, no sessions, no server-sent events). Only tools, nothing else.
 */
@Slf4j
@Service
public class McpServer {

    static final String LATEST_PROTOCOL_VERSION = "2025-06-18";
    private static final Set<String> SUPPORTED_PROTOCOL_VERSIONS =
            Set.of("2024-11-05", "2025-03-26", "2025-06-18");

    static final int PARSE_ERROR = -32700;
    static final int INVALID_REQUEST = -32600;
    static final int METHOD_NOT_FOUND = -32601;
    static final int INVALID_PARAMS = -32602;
    static final int INTERNAL_ERROR = -32603;

    private final ObjectMapper objectMapper;
    private final Map<String, McpTool> tools;

    public McpServer(ObjectMapper objectMapper, List<McpTool> tools) {
        this.objectMapper = objectMapper;
        Map<String, McpTool> byName = new LinkedHashMap<>();
        tools.forEach(tool -> byName.put(tool.name(), tool));
        this.tools = byName;
    }

    /**
     * Handles one JSON-RPC message or a batch. Empty means "nothing to answer"
     * (only notifications or responses were sent).
     */
    public Optional<JsonNode> handle(JsonNode payload) {
        if (payload == null || payload.isNull() || payload.isMissingNode()) {
            return Optional.of(error(null, PARSE_ERROR, "Leere Anfrage."));
        }
        if (payload.isArray()) {
            ArrayNode answers = objectMapper.createArrayNode();
            payload.forEach(message -> handleMessage(message).ifPresent(answers::add));
            return answers.isEmpty() ? Optional.empty() : Optional.of(answers);
        }
        return handleMessage(payload);
    }

    private Optional<JsonNode> handleMessage(JsonNode message) {
        if (!message.isObject() || !message.has("method")) {
            // Responses from the client (or garbage) need no answer when they carry no id
            return message.isObject() && message.has("id") && !message.has("result") && !message.has("error")
                    ? Optional.of(error(message.get("id"), INVALID_REQUEST, "Ungültige Anfrage."))
                    : Optional.empty();
        }
        JsonNode id = message.get("id");
        boolean notification = id == null || id.isNull();
        String method = message.get("method").asString();
        JsonNode params = message.path("params");
        if (notification) {
            return Optional.empty();
        }
        try {
            return Optional.of(switch (method) {
                case "initialize" -> result(id, initialize(params));
                case "ping" -> result(id, objectMapper.createObjectNode());
                case "tools/list" -> result(id, listTools());
                case "tools/call" -> callTool(id, params);
                default -> error(id, METHOD_NOT_FOUND, "Unbekannte Methode: " + method);
            });
        } catch (RuntimeException e) {
            log.warn("MCP method {} failed", method, e);
            return Optional.of(error(id, INTERNAL_ERROR, "Interner Fehler."));
        }
    }

    private ObjectNode initialize(JsonNode params) {
        String requested = params.path("protocolVersion").asString("");
        ObjectNode result = objectMapper.createObjectNode();
        result.put("protocolVersion", SUPPORTED_PROTOCOL_VERSIONS.contains(requested)
                ? requested : LATEST_PROTOCOL_VERSION);
        result.putObject("capabilities").putObject("tools").put("listChanged", false);
        ObjectNode serverInfo = result.putObject("serverInfo");
        serverInfo.put("name", "household-manager");
        serverInfo.put("version", "1.0.0");
        result.put("instructions", "Steuert den Haushalt von Benedikt. Antworte kurz auf Deutsch.");
        return result;
    }

    private ObjectNode listTools() {
        ObjectNode result = objectMapper.createObjectNode();
        ArrayNode list = result.putArray("tools");
        tools.values().forEach(tool -> {
            ObjectNode entry = list.addObject();
            entry.put("name", tool.name());
            entry.put("description", tool.description());
            entry.set("inputSchema", tool.inputSchema());
        });
        return result;
    }

    private JsonNode callTool(JsonNode id, JsonNode params) {
        McpTool tool = tools.get(params.path("name").asString(""));
        if (tool == null) {
            return error(id, INVALID_PARAMS, "Unbekanntes Werkzeug: " + params.path("name").asString(""));
        }
        JsonNode arguments = params.path("arguments");
        if (!arguments.isObject()) {
            arguments = objectMapper.createObjectNode();
        }
        try {
            return result(id, toolResult(tool.call(arguments), false));
        } catch (McpToolException e) {
            return result(id, toolResult(e.getMessage(), true));
        } catch (RuntimeException e) {
            log.warn("MCP tool {} failed", tool.name(), e);
            return result(id, toolResult("Das hat nicht geklappt.", true));
        }
    }

    private ObjectNode toolResult(String text, boolean isError) {
        ObjectNode result = objectMapper.createObjectNode();
        ObjectNode content = result.putArray("content").addObject();
        content.put("type", "text");
        content.put("text", text);
        result.put("isError", isError);
        return result;
    }

    private ObjectNode result(JsonNode id, JsonNode result) {
        ObjectNode response = envelope(id);
        response.set("result", result);
        return response;
    }

    ObjectNode error(JsonNode id, int code, String message) {
        ObjectNode response = envelope(id);
        ObjectNode error = response.putObject("error");
        error.put("code", code);
        error.put("message", message);
        return response;
    }

    private ObjectNode envelope(JsonNode id) {
        ObjectNode response = objectMapper.createObjectNode();
        response.put("jsonrpc", "2.0");
        response.set("id", id == null ? objectMapper.nullNode() : id);
        return response;
    }
}
