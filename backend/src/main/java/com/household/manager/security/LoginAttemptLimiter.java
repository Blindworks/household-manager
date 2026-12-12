package com.household.manager.security;

import com.household.manager.exception.TooManyRequestsException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Brute-force protection for the app login, so the app can be reached from the
 * internet without Cloudflare Access in front of it. Failed attempts are counted
 * per user name and per client address; after {@link #MAX_FAILURES} failures
 * within {@link #WINDOW} the key is locked for {@link #LOCK}. Memory only: a
 * restart clears all locks.
 */
@Component
public class LoginAttemptLimiter {

    static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(15);
    static final Duration LOCK = Duration.ofMinutes(15);

    private final Clock clock;
    private final Map<String, Deque<Instant>> failures = new ConcurrentHashMap<>();
    private final Map<String, Instant> lockedUntil = new ConcurrentHashMap<>();

    public LoginAttemptLimiter(Clock clock) {
        this.clock = clock;
    }

    /** Throws {@link TooManyRequestsException} when the user name or the client is locked. */
    public void checkAllowed(String username, HttpServletRequest request) {
        Instant now = clock.instant();
        for (String key : keys(username, request)) {
            Instant until = lockedUntil.get(key);
            if (until != null && now.isBefore(until)) {
                long minutes = Math.max(1, Duration.between(now, until).toMinutes() + 1);
                throw new TooManyRequestsException(
                        "Zu viele Fehlversuche. Bitte in " + minutes + " Minuten erneut versuchen.");
            }
            if (until != null) {
                lockedUntil.remove(key, until);
            }
        }
    }

    public void recordFailure(String username, HttpServletRequest request) {
        Instant now = clock.instant();
        for (String key : keys(username, request)) {
            Deque<Instant> attempts = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
            synchronized (attempts) {
                attempts.addLast(now);
                while (!attempts.isEmpty() && attempts.peekFirst().isBefore(now.minus(WINDOW))) {
                    attempts.removeFirst();
                }
                if (attempts.size() >= MAX_FAILURES) {
                    lockedUntil.put(key, now.plus(LOCK));
                    attempts.clear();
                }
            }
        }
    }

    public void recordSuccess(String username, HttpServletRequest request) {
        for (String key : keys(username, request)) {
            failures.remove(key);
            lockedUntil.remove(key);
        }
    }

    private static String[] keys(String username, HttpServletRequest request) {
        String user = "user:" + (username == null ? "" : username.trim().toLowerCase(Locale.ROOT));
        return new String[] {user, "client:" + clientAddress(request)};
    }

    /** Cloudflare sets CF-Connecting-IP; nginx sets X-Real-IP for LAN clients. */
    static String clientAddress(HttpServletRequest request) {
        String cf = request.getHeader("CF-Connecting-IP");
        if (cf != null && !cf.isBlank()) {
            return cf.trim();
        }
        String real = request.getHeader("X-Real-IP");
        if (real != null && !real.isBlank()) {
            return real.trim();
        }
        return String.valueOf(request.getRemoteAddr());
    }
}
