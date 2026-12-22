package com.household.manager.doorkey;

import com.household.manager.audit.AuditActorContext;
import com.household.manager.exception.TooManyRequestsException;
import com.household.manager.mcp.FrontDoorResolver;
import com.household.manager.mcp.McpToolException;
import com.household.manager.model.entity.DoorKey;
import com.household.manager.nuki.NukiException;
import com.household.manager.nuki.NukiLockAction;
import com.household.manager.nuki.NukiLockService;
import com.household.manager.nuki.dto.NukiLockResponse;
import com.household.manager.push.PushNotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DoorOpenServiceTest {

    private static final Instant START = Instant.parse("2026-12-22T14:00:00Z");

    private final FrontDoorResolver resolver = mock(FrontDoorResolver.class);
    private final NukiLockService lockService = mock(NukiLockService.class);
    private final DoorKeyService keyService = mock(DoorKeyService.class);
    private final PushNotificationService push = mock(PushNotificationService.class);
    private final Clock clock = mock(Clock.class);
    private final DoorKey key = DoorKey.builder().id(1L).name("iPhone").build();
    private final DoorOpenService service = new DoorOpenService(resolver, lockService, keyService, push, clock);

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(START);
        when(resolver.frontDoor()).thenReturn(new NukiLockResponse(7L, "Haustür", "locked", "off", 80, false));
    }

    @Test
    void unlatchesUnderTheKeyNameAndNotifies() {
        AtomicReference<String> actor = new AtomicReference<>();
        doAnswer(call -> {
            actor.set(AuditActorContext.get().name());
            return null;
        }).when(lockService).executeAction(7L, NukiLockAction.UNLATCH);

        service.open(key);

        assertThat(actor.get()).isEqualTo("iPhone");
        assertThat(AuditActorContext.get()).isNull();
        verify(push, timeout(2000)).sendToAll(anyString(), contains("iPhone"));
        verify(keyService).markUsed(key);
    }

    @Test
    void aSecondScanWithinTheCooldownDoesNothing() {
        service.open(key);
        when(clock.instant()).thenReturn(START.plusSeconds(9));
        assertThatThrownBy(() -> service.open(key)).isInstanceOf(TooManyRequestsException.class);
        verify(lockService, times(1)).executeAction(anyLong(), any());

        when(clock.instant()).thenReturn(START.plusSeconds(10));
        service.open(key);
        verify(lockService, times(2)).executeAction(anyLong(), any());
    }

    @Test
    void aFailedOpeningCanBeRepeatedAtOnceAndSendsNoPush() {
        doThrow(new NukiException("offline", null)).when(lockService).executeAction(anyLong(), any());
        assertThatThrownBy(() -> service.open(key)).isInstanceOf(NukiException.class);
        assertThat(AuditActorContext.get()).isNull();
        verifyNoInteractions(push);

        doNothing().when(lockService).executeAction(anyLong(), any());
        service.open(key);
        verify(push, timeout(2000).times(1)).sendToAll(anyString(), anyString());
    }

    @Test
    void anAmbiguousDoorIsAClearError() {
        when(resolver.frontDoor()).thenThrow(new McpToolException("Mehrere Schlösser gefunden"));
        assertThatThrownBy(() -> service.open(key)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Mehrere Schlösser");
        verifyNoInteractions(lockService);
    }

    @Test
    void theNotificationIsSentEvenIfTheLastUseCannotBeStored() {
        doThrow(new IllegalStateException("db")).when(keyService).markUsed(key);
        service.open(key);
        verify(push, timeout(2000)).sendToAll(anyString(), anyString());
    }
}
