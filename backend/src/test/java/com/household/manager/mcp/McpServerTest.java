package com.household.manager.mcp;

import com.household.manager.nuki.NukiLockAction;
import com.household.manager.nuki.NukiLockService;
import com.household.manager.nuki.dto.NukiLockResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class McpServerTest {

    private final ObjectMapper objectMapper = JsonMapper.builder().build();
    private final NukiLockService lockService = mock(NukiLockService.class);
    private McpServer server;

    @BeforeEach
    void setUp() {
        FrontDoorResolver resolver = new FrontDoorResolver(lockService);
        server = new McpServer(objectMapper, List.of(
                new FrontDoorStatusTool(resolver, objectMapper),
                new FrontDoorLockTool(resolver, lockService, objectMapper)));
    }

    private JsonNode send(String json) {
        return server.handle(objectMapper.readTree(json)).orElse(null);
    }

    private static NukiLockResponse lock(String state, String doorState) {
        return new NukiLockResponse(42L, "Haustür", state, doorState, 80, false);
    }

    @Test
    void initializeEchoesSupportedVersionAndOffersTools() {
        JsonNode answer = send("""
                {"jsonrpc":"2.0","id":1,"method":"initialize",
                 "params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"grok"}}}""");

        assertThat(answer.path("id").asInt()).isEqualTo(1);
        assertThat(answer.path("result").path("protocolVersion").asString()).isEqualTo("2025-03-26");
        assertThat(answer.path("result").path("capabilities").has("tools")).isTrue();
    }

    @Test
    void initializeFallsBackToLatestForUnknownVersion() {
        JsonNode answer = send("""
                {"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2099-01-01"}}""");

        assertThat(answer.path("result").path("protocolVersion").asString())
                .isEqualTo(McpServer.LATEST_PROTOCOL_VERSION);
    }

    @Test
    void notificationGetsNoAnswer() {
        assertThat(server.handle(objectMapper.readTree(
                "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}"))).isEmpty();
    }

    @Test
    void toolListContainsNoWayToOpenTheDoor() {
        JsonNode tools = send("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}")
                .path("result").path("tools");

        assertThat(tools).extracting(tool -> tool.path("name").asString())
                .containsExactly("get_front_door_status", "lock_front_door");
    }

    @Test
    void unknownMethodIsJsonRpcError() {
        JsonNode answer = send("{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"resources/list\"}");

        assertThat(answer.path("error").path("code").asInt()).isEqualTo(McpServer.METHOD_NOT_FOUND);
    }

    @Test
    void statusDescribesLockAndDoor() {
        when(lockService.listLocks()).thenReturn(List.of(lock("locked", "off")));

        JsonNode result = send("""
                {"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"get_front_door_status"}}""")
                .path("result");

        assertThat(result.path("isError").asBoolean()).isFalse();
        assertThat(result.path("content").get(0).path("text").asString())
                .isEqualTo("Haustür: verriegelt, Tür geschlossen. Akku 80 %.");
    }

    @Test
    void lockSendsLockOnlyWhenNotLocked() {
        when(lockService.listLocks()).thenReturn(List.of(lock("unlocked", null)));

        JsonNode result = send("""
                {"jsonrpc":"2.0","id":5,"method":"tools/call","params":{"name":"lock_front_door","arguments":{}}}""")
                .path("result");

        verify(lockService).executeAction(42L, NukiLockAction.LOCK);
        assertThat(result.path("content").get(0).path("text").asString()).isEqualTo("Die Haustür wird verriegelt.");
    }

    @Test
    void lockDoesNothingWhenAlreadyLocked() {
        when(lockService.listLocks()).thenReturn(List.of(lock("locked", null)));

        send("""
                {"jsonrpc":"2.0","id":6,"method":"tools/call","params":{"name":"lock_front_door"}}""");

        verify(lockService, never()).executeAction(anyLong(), any());
    }

    @Test
    void severalLocksIsToolError() {
        when(lockService.listLocks()).thenReturn(List.of(lock("locked", null), lock("locked", null)));

        JsonNode result = send("""
                {"jsonrpc":"2.0","id":7,"method":"tools/call","params":{"name":"get_front_door_status"}}""")
                .path("result");

        assertThat(result.path("isError").asBoolean()).isTrue();
    }

    @Test
    void failingSourceIsToolErrorNotException() {
        when(lockService.listLocks()).thenThrow(new IllegalStateException("cloud down"));

        JsonNode result = send("""
                {"jsonrpc":"2.0","id":8,"method":"tools/call","params":{"name":"get_front_door_status"}}""")
                .path("result");

        assertThat(result.path("isError").asBoolean()).isTrue();
        assertThat(result.path("content").get(0).path("text").asString()).doesNotContain("cloud down");
    }

    @Test
    void batchAnswersOnlyRequests() {
        JsonNode answer = send("""
                [{"jsonrpc":"2.0","method":"notifications/initialized"},
                 {"jsonrpc":"2.0","id":9,"method":"ping"}]""");

        assertThat(answer.isArray()).isTrue();
        assertThat(answer).hasSize(1);
    }
}
