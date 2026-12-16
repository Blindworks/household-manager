package com.household.manager.mcp;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Remote MCP endpoint for voice assistants (Grok in the Tesla). Only machine
 * clients with a service token reach it (see SecurityConfig).
 */
@RestController
@RequiredArgsConstructor
public class McpController {

    private final McpServer mcpServer;
    private final ObjectMapper objectMapper;

    @PostMapping(value = "/v1/mcp", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<JsonNode> handle(@RequestBody(required = false) String body) {
        JsonNode payload;
        try {
            payload = body == null ? null : objectMapper.readTree(body);
        } catch (JacksonException e) {
            return ResponseEntity.badRequest()
                    .body(mcpServer.error(null, McpServer.PARSE_ERROR, "Kein gültiges JSON."));
        }
        return mcpServer.handle(payload)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.accepted().build());
    }

    /** Stateless server: no server-initiated event stream. */
    @GetMapping("/v1/mcp")
    public ResponseEntity<Void> stream() {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).build();
    }
}
