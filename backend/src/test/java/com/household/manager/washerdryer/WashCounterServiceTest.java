package com.household.manager.washerdryer;

import com.household.manager.audit.AuditService;
import com.household.manager.push.PushNotificationService;
import com.household.manager.service.ApplicationSettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WashCounterServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 27, 16, 0);

    private final Map<String, String> stored = new HashMap<>();
    private final ApplicationSettingsService settings = mock(ApplicationSettingsService.class);
    private final PushNotificationService push = mock(PushNotificationService.class);
    private final WasherDryerEntityReporter reporter = mock(WasherDryerEntityReporter.class);
    private final WashCounterService service = new WashCounterService(settings, mock(AuditService.class), push,
            reporter, Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE));

    @BeforeEach
    void setUp() {
        when(settings.getSettingsByCategory(WashCounterService.CATEGORY)).thenAnswer(i -> new HashMap<>(stored));
        doAnswer(i -> {
            stored.putAll(i.getArgument(1));
            return null;
        }).when(settings).saveSettings(eq(WashCounterService.CATEGORY), anyMap());
    }

    @Test
    void startsAtZeroWithDefaultThreshold() {
        assertThat(service.current()).isEqualTo(new WashCount(0, 0, 30, true, null));
    }

    @Test
    void finishedWashIsCountedOncePerRun() {
        finishWash(NOW.minusHours(2));
        finishWash(NOW.minusHours(2));

        assertThat(service.current().washesSinceCleaning()).isEqualTo(1);
        assertThat(service.current().totalWashes()).isEqualTo(1);
    }

    @Test
    void dryerRunIsNotCounted() {
        service.onDetectionStep(state(MachineMode.DRYER, NOW.minusHours(1), null),
                state(MachineMode.OFF, null, MachineMode.DRYER));

        assertThat(service.current().totalWashes()).isZero();
    }

    @Test
    void washFollowedDirectlyByTheDryerIsCounted() {
        service.onDetectionStep(state(MachineMode.WASHER, NOW.minusHours(2), null),
                state(MachineMode.DRYER, NOW.minusHours(2), null));

        assertThat(service.current().totalWashes()).isEqualTo(1);
    }

    @Test
    void slowlyStartingDryerIsNotCountedAsWash() {
        service.onDetectionStep(state(MachineMode.WASHER, NOW.minusMinutes(5), null),
                state(MachineMode.DRYER, NOW.minusMinutes(5), null));

        assertThat(service.current().totalWashes()).isZero();
    }

    @Test
    void reachingTheThresholdNotifiesOnlyOnce() {
        stored.put(WashCounterService.KEY_SINCE_CLEANING, "28");

        finishWash(NOW.minusHours(9));
        verify(push, after(200).never()).sendToAll(anyString(), anyString());

        finishWash(NOW.minusHours(6));
        finishWash(NOW.minusHours(3));

        verify(push, timeout(2000)).sendToAll(eq("Trommelreinigung fällig"), contains("30 Waschgänge"));
        verify(push, after(200).times(1)).sendToAll(anyString(), anyString());
        assertThat(service.current().isCleaningDue()).isTrue();
    }

    @Test
    void pushCanBeSwitchedOff() {
        stored.put(WashCounterService.KEY_SINCE_CLEANING, "29");
        stored.put(WashCounterService.KEY_PUSH_ENABLED, "false");

        finishWash(NOW.minusHours(1));

        verify(push, after(200).never()).sendToAll(anyString(), anyString());
        assertThat(service.current().isCleaningDue()).isTrue();
    }

    @Test
    void cleaningResetsTheCountAndRearmsTheReminderButKeepsTheTotal() {
        stored.put(WashCounterService.KEY_SINCE_CLEANING, "31");
        stored.put(WashCounterService.KEY_TOTAL, "80");
        stored.put(WashCounterService.KEY_NOTIFIED, "true");

        WashCount count = service.markDrumCleaned();

        assertThat(count).isEqualTo(new WashCount(0, 80, 30, true, NOW));
        assertThat(stored).containsEntry(WashCounterService.KEY_NOTIFIED, "false");
        verify(reporter).reportWashCount(count);
    }

    @Test
    void savingSettingsWithoutCorrectionKeepsTheCount() {
        stored.put(WashCounterService.KEY_SINCE_CLEANING, "12");

        assertThat(service.update(new WashCountUpdateRequest(40, false, null)))
                .isEqualTo(new WashCount(12, 0, 40, false, null));
        assertThat(service.update(new WashCountUpdateRequest(40, false, 25)).washesSinceCleaning()).isEqualTo(25);
    }

    @Test
    void invalidSettingsAreRejected() {
        assertThatThrownBy(() -> service.update(new WashCountUpdateRequest(4, true, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.update(new WashCountUpdateRequest(30, true, -1)))
                .isInstanceOf(IllegalArgumentException.class);
        verify(settings, never()).saveSettings(any(), anyMap());
    }

    @Test
    void databaseErrorNeverReachesTheDetectionAndNeverOverwritesTheCount() {
        when(settings.getSettingsByCategory(any())).thenThrow(new IllegalStateException("db"));

        assertThatCode(() -> finishWash(NOW.minusHours(1))).doesNotThrowAnyException();
        verify(settings, never()).saveSettings(any(), anyMap());
    }

    private void finishWash(LocalDateTime startedAt) {
        service.onDetectionStep(state(MachineMode.WASHER, startedAt, null),
                state(MachineMode.OFF, null, MachineMode.WASHER));
    }

    private static WasherDryerState state(MachineMode mode, LocalDateTime runningSince, MachineMode lastFinished) {
        return new WasherDryerState(mode, runningSince, null, lastFinished, null);
    }
}
