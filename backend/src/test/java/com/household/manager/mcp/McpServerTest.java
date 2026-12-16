package com.household.manager.mcp;

import com.household.manager.entitystate.EntityStateService;
import com.household.manager.model.entity.EntityState;
import com.household.manager.nuki.NukiLockAction;
import com.household.manager.nuki.NukiLockService;
import com.household.manager.nuki.dto.NukiLockResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class McpServerTest {

    private final ObjectMapper objectMapper = JsonMapper.builder().build();
    private final NukiLockService lockService = mock(NukiLockService.class);
    private final EntityStateService entityStateService = mock(EntityStateService.class);
    private final CarAtHomeCheck carAtHomeCheck = mock(CarAtHomeCheck.class);
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-16T18:00:00Z"));
    private McpServer server;

    @BeforeEach
    void setUp() {
        when(entityStateService.getByEntityId(FrontDoorResolver.DOOR_CONTACT_ENTITY_ID)).thenReturn(Optional.empty());
        FrontDoorResolver resolver = new FrontDoorResolver(lockService, entityStateService);
        server = new McpServer(objectMapper, List.of(
                new FrontDoorStatusTool(resolver, objectMapper),
                new FrontDoorLockTool(resolver, lockService, objectMapper),
                new FrontDoorOpenTool(resolver, lockService, carAtHomeCheck, objectMapper, clock)));
    }

    private void contact(String state) {
        EntityState entity = new EntityState();
        entity.setState(state);
        when(entityStateService.getByEntityId(FrontDoorResolver.DOOR_CONTACT_ENTITY_ID))
                .thenReturn(Optional.of(entity));
    }

    private JsonNode callOpen(String code) {
        String arguments = code == null ? "{}" : "{\"confirmation_code\":\"" + code + "\"}";
        return send("{\"jsonrpc\":\"2.0\",\"id\":20,\"method\":\"tools/call\",\"params\":"
                + "{\"name\":\"open_front_door\",\"arguments\":" + arguments + "}}").path("result");
    }

    private static String text(JsonNode result) {
        return result.path("content").get(0).path("text").asString();
    }

    private static String codeIn(String text) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\"(\\d{4})\"").matcher(text);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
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
    void toolListHasNoPlainUnlock() {
        JsonNode tools = send("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}")
                .path("result").path("tools");

        assertThat(tools).extracting(tool -> tool.path("name").asString())
                .containsExactly("get_front_door_status", "lock_front_door", "open_front_door");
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
                .isEqualTo("Haustür: Tür geschlossen, Schloss verriegelt. Akku 80 %.");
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

    @Test
    void statusPrefersTheIkeaContactOverTheNukiSensor() {
        when(lockService.listLocks()).thenReturn(List.of(lock("unlocked", null)));
        contact("off");

        JsonNode result = send("""
                {"jsonrpc":"2.0","id":10,"method":"tools/call","params":{"name":"get_front_door_status"}}""")
                .path("result");

        assertThat(text(result)).isEqualTo("Haustür: Tür geschlossen, Schloss entriegelt (nicht abgeschlossen). Akku 80 %.");
    }

    @Test
    void statusLeavesOutAnUnknownDoor() {
        when(lockService.listLocks()).thenReturn(List.of(lock("locked", null)));
        contact("unavailable");

        JsonNode result = send("""
                {"jsonrpc":"2.0","id":11,"method":"tools/call","params":{"name":"get_front_door_status"}}""")
                .path("result");

        assertThat(text(result)).isEqualTo("Haustür: Schloss verriegelt. Akku 80 %.");
    }

    @Test
    void lockRefusesWhileTheDoorStandsOpen() {
        when(lockService.listLocks()).thenReturn(List.of(lock("unlocked", null)));
        contact("on");

        send("""
                {"jsonrpc":"2.0","id":12,"method":"tools/call","params":{"name":"lock_front_door"}}""");

        verify(lockService, never()).executeAction(anyLong(), any());
    }

    @Test
    void openNeedsASecondCallWithTheCode() {
        when(lockService.listLocks()).thenReturn(List.of(lock("locked", null)));

        JsonNode first = callOpen(null);
        verify(lockService, never()).executeAction(anyLong(), any());
        String code = codeIn(text(first));

        clock.advance(5);
        JsonNode second = callOpen(code);

        verify(lockService).executeAction(42L, NukiLockAction.UNLATCH);
        assertThat(text(second)).isEqualTo("Die Haustür wird geöffnet.");
    }

    @Test
    void openRefusesAWrongCodeAndUsesUpTheQuestion() {
        when(lockService.listLocks()).thenReturn(List.of(lock("locked", null)));
        String code = codeIn(text(callOpen(null)));
        String wrong = code.equals("0000") ? "0001" : "0000";

        clock.advance(5);
        assertThat(callOpen(wrong).path("isError").asBoolean()).isTrue();
        assertThat(callOpen(code).path("isError").asBoolean()).isTrue();

        verify(lockService, never()).executeAction(anyLong(), any());
    }

    @Test
    void openRefusesAnInstantConfirmation() {
        when(lockService.listLocks()).thenReturn(List.of(lock("locked", null)));
        String code = codeIn(text(callOpen(null)));

        clock.advance(1);

        assertThat(callOpen(code).path("isError").asBoolean()).isTrue();
        verify(lockService, never()).executeAction(anyLong(), any());
    }

    @Test
    void openRefusesAnExpiredCode() {
        when(lockService.listLocks()).thenReturn(List.of(lock("locked", null)));
        String code = codeIn(text(callOpen(null)));

        clock.advance(FrontDoorOpenTool.CODE_VALIDITY.toSeconds() + 1);

        assertThat(callOpen(code).path("isError").asBoolean()).isTrue();
        verify(lockService, never()).executeAction(anyLong(), any());
    }

    @Test
    void openWithoutAQuestionIsRefused() {
        when(lockService.listLocks()).thenReturn(List.of(lock("locked", null)));

        assertThat(callOpen("1234").path("isError").asBoolean()).isTrue();
        verify(lockService, never()).executeAction(anyLong(), any());
    }

    @Test
    void openRefusesWhenTheCarIsNotAtHomeOnTheSecondCall() {
        when(lockService.listLocks()).thenReturn(List.of(lock("locked", null)));
        String code = codeIn(text(callOpen(null)));
        doThrow(new McpToolException("Das Auto steht nicht zu Hause.")).when(carAtHomeCheck).requireCarAtHome();

        clock.advance(5);
        JsonNode result = callOpen(code);

        assertThat(result.path("isError").asBoolean()).isTrue();
        assertThat(text(result)).isEqualTo("Das Auto steht nicht zu Hause.");
        verify(lockService, never()).executeAction(anyLong(), any());
    }

    @Test
    void openGivesNoCodeWhenTheCarIsAway() {
        when(lockService.listLocks()).thenReturn(List.of(lock("locked", null)));
        doThrow(new McpToolException("Das Auto steht nicht zu Hause.")).when(carAtHomeCheck).requireCarAtHome();

        JsonNode result = callOpen(null);

        assertThat(result.path("isError").asBoolean()).isTrue();
        assertThat(text(result)).doesNotContainPattern("\\d{4}");
    }

    @Test
    void openDoesNothingWhenTheDoorStandsOpen() {
        when(lockService.listLocks()).thenReturn(List.of(lock("unlatched", null)));
        contact("on");

        assertThat(text(callOpen(null))).isEqualTo("Die Haustür steht schon offen.");
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(long seconds) {
            now = now.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
