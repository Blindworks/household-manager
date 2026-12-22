package com.household.manager.doorkey;

import com.household.manager.audit.AuditActor;
import com.household.manager.audit.AuditActorContext;
import com.household.manager.exception.TooManyRequestsException;
import com.household.manager.mcp.FrontDoorResolver;
import com.household.manager.mcp.McpToolException;
import com.household.manager.model.entity.DoorKey;
import com.household.manager.nuki.NukiLockAction;
import com.household.manager.nuki.NukiLockService;
import com.household.manager.push.PushNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

/** Opens the front door for a checked {@link DoorKey}. This is the only thing a door key can do. */
@Service
@RequiredArgsConstructor
@Slf4j
public class DoorOpenService {

    /** A phone resting on the tag triggers several times; the latch must be pulled once. */
    static final Duration COOLDOWN = Duration.ofSeconds(10);

    private final FrontDoorResolver frontDoorResolver;
    private final NukiLockService lockService;
    private final DoorKeyService keyService;
    private final PushNotificationService pushService;
    private final Clock clock;

    private final AtomicReference<Instant> lastOpening = new AtomicReference<>(Instant.MIN);

    public void open(DoorKey key) {
        Instant previous = reserve();
        AuditActorContext.set(AuditActor.service(key.getName()));
        try {
            lockService.executeAction(frontDoorResolver.frontDoor().smartlockId(), NukiLockAction.UNLATCH);
        } catch (RuntimeException ex) {
            // Nobody should wait in front of a door that did not open
            lastOpening.set(previous);
            throw ex instanceof McpToolException ? new IllegalStateException(ex.getMessage()) : ex;
        } finally {
            AuditActorContext.clear();
        }
        log.info("Front door opened with door key '{}'", key.getName());
        // The door is open already: bookkeeping must neither fail nor delay the answer
        Thread.startVirtualThread(() -> afterOpening(key));
    }

    /** Claims the opening atomically; returns the previous time for a rollback. */
    private Instant reserve() {
        Instant now = clock.instant();
        Instant previous = lastOpening.get();
        boolean tooSoon = !previous.equals(Instant.MIN) && now.isBefore(previous.plus(COOLDOWN));
        if (tooSoon || !lastOpening.compareAndSet(previous, now)) {
            throw new TooManyRequestsException("Die Haustür wurde gerade erst geöffnet.");
        }
        return previous;
    }

    private void afterOpening(DoorKey key) {
        try {
            keyService.markUsed(key);
        } catch (RuntimeException ex) {
            log.warn("Last use of door key '{}' not stored: {}", key.getName(), ex.getMessage());
        }
        pushService.sendToAll("Haustür geöffnet", "Mit dem Schlüssel „" + key.getName() + "“.");
    }
}
