package com.household.manager.mcp;

import com.household.manager.dto.CurrentTemperatureReading;
import com.household.manager.service.TemperatureSeriesService;
import com.household.manager.tapo.hub.ThermostatMode;
import com.household.manager.thermostat.ThermostatDto;
import com.household.manager.thermostat.ThermostatService;
import com.household.manager.thermostat.ThermostatSetpointService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Heating by voice: which thermostats a room name hits, which values are allowed, and the wording. */
class McpHeatingToolsTest {

    /** 2027-01-01 13:00 in Berlin. */
    private final Clock clock = Clock.fixed(Instant.parse("2027-01-01T12:00:00Z"), ZoneId.of("Europe/Berlin"));
    private final LocalDateTime now = LocalDateTime.of(2027, 1, 1, 13, 0);
    private final ObjectMapper objectMapper = JsonMapper.builder().build();
    private final ThermostatService thermostatService = mock(ThermostatService.class);
    private final ThermostatSetpointService setpointService = mock(ThermostatSetpointService.class);
    private final TemperatureSeriesService temperatures = mock(TemperatureSeriesService.class);
    private final HeatingSetTool setTool = new HeatingSetTool(thermostatService, setpointService, objectMapper);
    private final HeatingStatusTool statusTool =
            new HeatingStatusTool(thermostatService, temperatures, objectMapper, clock);

    private static ThermostatDto thermostat(long id, String name, String group, ThermostatMode mode) {
        return new ThermostatDto(id, name, true, 24.0, mode == ThermostatMode.OFF ? 5.0 : 23.5, mode,
                mode == ThermostatMode.MANUAL, false, null, null, null, group);
    }

    private static ThermostatDto offline(long id, String name) {
        return new ThermostatDto(id, name, false, null, null, ThermostatMode.MANUAL, false, false, null,
                null, null, null);
    }

    @BeforeEach
    void house() {
        when(thermostatService.list()).thenReturn(List.of(
                thermostat(1, "Thermostat Wohnzimmer Fenster", "Wohnbereich", ThermostatMode.MANUAL),
                thermostat(2, "Thermostat Wohnzimmer Terrasse", "Wohnbereich", ThermostatMode.MANUAL),
                thermostat(3, "Büro", null, ThermostatMode.MANUAL),
                thermostat(4, "Bad", null, ThermostatMode.OFF),
                thermostat(5, "Gästebad", null, ThermostatMode.FROST_PROTECTION),
                thermostat(6, "Schlafzimmer links", null, ThermostatMode.MANUAL),
                thermostat(7, "Schlafzimmer rechts", null, ThermostatMode.MANUAL),
                offline(8, "Keller")));
    }

    private String set(String json) {
        return setTool.call(objectMapper.readTree(json));
    }

    @Test
    void setsOneRoomIgnoringCaseAndUmlautSpelling() {
        assertThat(set("{\"room\":\"buero\",\"temperature\":21.5}")).isEqualTo("Büro: auf 21,5 °C gestellt.");

        verify(setpointService).setTarget(3L, 21.5);
        verify(setpointService, never()).setMode(anyLong(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Wohnbereich", "Wohnzimmer"})
    void setsEveryMemberOfAGroup(String room) {
        set("{\"room\":\"" + room + "\",\"temperature\":21}");

        verify(setpointService).setTarget(1L, 21.0);
        verify(setpointService).setTarget(2L, 21.0);
        verify(setpointService, never()).setTarget(eq(3L), anyDouble());
    }

    @Test
    void exactNameWinsAndNeverHitsTheEndOfAWord() {
        set("{\"room\":\"Bad\",\"mode\":\"on\"}");

        verify(setpointService).setMode(4L, ThermostatMode.MANUAL);
        verify(setpointService, never()).setMode(eq(5L), any());
    }

    @Test
    void ambiguousUnknownOrMissingRoomChangesNothingAndListsTheNames() {
        assertThatThrownBy(() -> set("{\"room\":\"Schlafzimmer\",\"temperature\":18}"))
                .isInstanceOf(McpToolException.class)
                .hasMessageContaining("nicht eindeutig").hasMessageContaining("Schlafzimmer links, Schlafzimmer rechts");
        assertThatThrownBy(() -> set("{\"room\":\"Garage\",\"temperature\":18}"))
                .isInstanceOf(McpToolException.class).hasMessageContaining("Wohnbereich").hasMessageContaining("Büro");
        assertThatThrownBy(() -> set("{\"temperature\":18}")).isInstanceOf(McpToolException.class);
        verifyNoInteractions(setpointService);
    }

    @Test
    void frostProtectionIsLeftBeforeTheTargetIsSet() {
        set("{\"room\":\"Gästebad\",\"temperature\":22}");

        InOrder order = inOrder(setpointService);
        order.verify(setpointService).setMode(5L, ThermostatMode.MANUAL);
        order.verify(setpointService).setTarget(5L, 22.0);
    }

    @Test
    void allRoomsReportsOfflineAndFailedOnesButSetsTheRest() {
        when(setpointService.setMode(3L, ThermostatMode.OFF)).thenThrow(new IllegalStateException("hub 192.168.1.5"));

        String text = set("{\"room\":\"alle\",\"mode\":\"off\"}");

        assertThat(text).contains("Bad: ausgeschaltet.").contains("Büro: hat nicht geklappt.")
                .contains("Keller: nicht erreichbar, nichts geändert.").doesNotContain("192.168");
        verify(setpointService).setMode(7L, ThermostatMode.OFF);
        verify(setpointService, never()).setMode(eq(8L), any());
    }

    @Test
    void nothingDoneIsAToolError() {
        assertThatThrownBy(() -> set("{\"room\":\"Keller\",\"temperature\":18}"))
                .isInstanceOf(McpToolException.class).hasMessageContaining("nicht erreichbar");
        verifyNoInteractions(setpointService);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "\"temperature\":5", "\"temperature\":24.5", "\"temperature\":21.3", "\"temperature\":\"NaN\"",
            "\"temperature\":\"warm\"", "\"mode\":\"boost\"", "\"temperature\":21,\"mode\":\"off\"", "\"x\":1"})
    void rejectsInvalidValues(String argument) {
        assertThatThrownBy(() -> set("{\"room\":\"Büro\"," + argument + "}")).isInstanceOf(McpToolException.class);
        verifyNoInteractions(setpointService);
    }

    @Test
    void statusPrefersRoomValuesAndNamesEveryState() {
        when(thermostatService.list()).thenReturn(List.of(
                new ThermostatDto(1L, "Thermostat Büro", true, 27.0, 26.5, ThermostatMode.MANUAL, true, true, null,
                        "dirigera:3", 21.0, null),
                new ThermostatDto(2L, "Flur", true, 19.0, 18.0, ThermostatMode.MANUAL, false, false, null,
                        "dirigera:4", null, "Unten"),
                thermostat(4, "Bad", null, ThermostatMode.OFF),
                offline(8, "Keller")));
        when(temperatures.getCurrent()).thenReturn(List.of(
                room("dirigera:3", "19.8", now.minusMinutes(5)), room("dirigera:4", "12.0", now.minusHours(2))));

        assertThat(statusTool.call(null)).isEqualTo("""
                Büro: 19,8 °C im Raum, Soll 21,0 °C, heizt gerade, Batterie schwach.
                Flur (Gruppe Unten): 19,0 °C am Heizkörper, Soll 18,0 °C, heizt gerade nicht.
                Bad: 24,0 °C am Heizkörper, Heizung aus.
                Keller: Thermostat nicht erreichbar.""");
    }

    @Test
    void statusSurvivesMissingRoomReadings() {
        when(temperatures.getCurrent()).thenThrow(new IllegalStateException("db down"));

        assertThat(statusTool.call(null)).contains("Büro: 24,0 °C am Heizkörper").doesNotContain("db down");
    }

    private static CurrentTemperatureReading room(String sensorId, String temperature, LocalDateTime measuredAt) {
        return CurrentTemperatureReading.builder().sensorId(sensorId)
                .temperature(new BigDecimal(temperature)).measuredAt(measuredAt).build();
    }
}
