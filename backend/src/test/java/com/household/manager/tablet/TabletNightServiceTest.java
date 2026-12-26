package com.household.manager.tablet;

import com.household.manager.audit.AuditService;
import com.household.manager.service.ApplicationSettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TabletNightServiceTest {

    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");

    private final ApplicationSettingsService store = mock(ApplicationSettingsService.class);
    private final AuditService audit = mock(AuditService.class);
    private final Clock clock = mock(Clock.class);
    private final Map<String, String> stored = new HashMap<>();
    private final TabletNightService service = new TabletNightService(store, audit, clock);

    @BeforeEach
    void setUp() {
        when(clock.getZone()).thenReturn(BERLIN);
        when(store.getSettingsByCategory("TABLET_NIGHT")).thenReturn(stored);
        doAnswer(call -> {
            stored.putAll(call.getArgument(1));
            return null;
        }).when(store).saveSettings(eq("TABLET_NIGHT"), anyMap());
    }

    private void at(String localDateTime) {
        Instant instant = LocalDateTime.parse(localDateTime).atZone(BERLIN).toInstant();
        when(clock.instant()).thenReturn(instant);
    }

    @ParameterizedTest
    @CsvSource({"19:59,false", "20:00,true", "23:30,true", "06:59,true", "07:00,false", "12:00,false"})
    void nightRunsFromEightToSevenInHouseholdTime(String time, boolean active) {
        at("2026-12-26T" + time);
        assertThat(service.status().active()).isEqualTo(active);
    }

    @Test
    void switchedOffMeansNeverActive() {
        stored.put("enabled", "false");
        at("2026-12-26T23:00");
        assertThat(service.status()).isEqualTo(new TabletNightStatus(false, false, "07:00", 10));
    }

    @Test
    void pauseHoldsPastMidnightAndEndsWithTheNight() {
        at("2026-12-26T21:00");
        assertThat(service.pause()).isEqualTo(new TabletNightStatus(false, true, "07:00", 10));
        at("2026-12-27T06:59");
        assertThat(service.status().paused()).isTrue();
        at("2026-12-27T20:00");
        assertThat(service.status().active()).isTrue();
    }

    @Test
    void pauseAfterMidnightEndsTheSameMorning() {
        at("2026-12-27T01:00");
        service.pause();
        at("2026-12-27T20:00");
        assertThat(service.status().active()).isTrue();
    }

    @Test
    void resumeRestoresTheNightRest() {
        at("2026-12-26T21:00");
        service.pause();
        assertThat(service.resume().active()).isTrue();
    }

    @Test
    void pauseOutsideTheNightDoesNothing() {
        at("2026-12-26T12:00");
        service.pause();
        verify(store, never()).saveSettings(any(), anyMap());
    }

    @Test
    void readingNeverThrows() {
        when(store.getSettingsByCategory(any())).thenThrow(new IllegalStateException("db"));
        assertThat(service.settings()).isEqualTo(TabletNightSettings.defaults());
    }

    @Test
    void unusableStoredValuesFallBackToTheDefaults() {
        stored.putAll(Map.of("from", "abc", "to", "25:00", "brightness_percent", "0", "paused_until", "x"));
        at("2026-12-26T21:00");
        assertThat(service.settings()).isEqualTo(TabletNightSettings.defaults());
        assertThat(service.status().active()).isTrue();
    }

    @Test
    void savesAndAudits() {
        TabletNightSettings settings = new TabletNightSettings(true, "21:30", "06:00", 5);
        service.update(settings);
        assertThat(service.settings()).isEqualTo(settings);
        verify(audit).record(eq("tablet.night.settings.update"), any());
    }

    @ParameterizedTest
    @CsvSource({"20:00,20:00,10", "abc,07:00,10", "20:00,,10", "20:00,07:00,0", "20:00,07:00,101"})
    void refusesInvalidSettings(String from, String to, int brightness) {
        assertThatThrownBy(() -> service.update(new TabletNightSettings(true, from, to, brightness)))
                .isInstanceOf(IllegalArgumentException.class);
        verify(store, never()).saveSettings(any(), anyMap());
    }
}
