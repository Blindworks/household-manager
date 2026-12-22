package com.household.manager.security;

import com.household.manager.exception.TooManyRequestsException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Brute-force protection for the login, needed since the app is reachable from
 * the internet without Cloudflare Access in front. Failures are counted per
 * user name and per client address: after {@link #MAX_FAILURES_PER_USER}
 * failures of a name, or {@link #MAX_FAILURES_PER_ADDRESS} from one address,
 * within {@link #WINDOW}, further logins are refused for a lock period that
 * doubles with each repeated lock (up to {@link #MAX_LOCK}). A locked attempt
 * never checks the password, so a lock gives no password oracle. A successful
 * login clears the counters of its name and address. State lives in memory only.
 */
@Component
public class LoginThrottle {

    static final int MAX_FAILURES_PER_USER = 5;
    static final int MAX_FAILURES_PER_ADDRESS = 20;
    static final Duration WINDOW = Duration.ofMinutes(15);
    static final Duration FIRST_LOCK = Duration.ofMinutes(15);
    static final Duration MAX_LOCK = Duration.ofHours(24);
    /** Entries are pruned once the map grows past this, so a flood of names cannot fill the memory. */
    private static final int PRUNE_THRESHOLD = 10_000;

    /** Set by Cloudflare for every request through the tunnel; overwrites any client-supplied value. */
    static final String CLOUDFLARE_CLIENT_IP_HEADER = "CF-Connecting-IP";
    /** Set by the frontend nginx to the address it saw (LAN client or the tunnel container). */
    static final String NGINX_CLIENT_IP_HEADER = "X-Real-IP";

    private final Clock clock;
    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();

    public LoginThrottle(Clock clock) {
        this.clock = clock;
    }

    /** Throws 429 if the name or the address of this request is currently locked. */
    public void checkAllowed(String username, HttpServletRequest request) {
        Instant now = clock.instant();
        Instant until = latest(lockedUntil(userKey(username), now), lockedUntil(addressKey(request), now));
        if (until != null) {
            long minutes = Math.max(1, (Duration.between(now, until).toSeconds() + 59) / 60);
            throw new TooManyRequestsException(
                    "Zu viele Fehlversuche. Bitte in " + minutes + " Minuten erneut versuchen.");
        }
    }

    public void recordFailure(String username, HttpServletRequest request) {
        Instant now = clock.instant();
        register(userKey(username), MAX_FAILURES_PER_USER, now);
        register(addressKey(request), MAX_FAILURES_PER_ADDRESS, now);
        if (attempts.size() > PRUNE_THRESHOLD) {
            attempts.values().removeIf(a -> a.expired(now));
        }
    }

    public void recordSuccess(String username, HttpServletRequest request) {
        attempts.remove(userKey(username));
        attempts.remove(addressKey(request));
    }

    private Instant lockedUntil(String key, Instant now) {
        Attempts a = attempts.get(key);
        return a != null && a.lockedUntil != null && a.lockedUntil.isAfter(now) ? a.lockedUntil : null;
    }

    private void register(String key, int maxFailures, Instant now) {
        attempts.compute(key, (k, existing) -> {
            Attempts a = existing != null ? existing : new Attempts();
            if (a.windowStart == null || Duration.between(a.windowStart, now).compareTo(WINDOW) > 0) {
                a.windowStart = now;
                a.failures = 0;
            }
            a.failures++;
            a.lastFailure = now;
            if (a.failures >= maxFailures) {
                Duration lock = FIRST_LOCK.multipliedBy(1L << Math.min(a.locks, 10));
                a.lockedUntil = now.plus(lock.compareTo(MAX_LOCK) > 0 ? MAX_LOCK : lock);
                a.locks++;
                a.failures = 0;
                a.windowStart = null;
            }
            return a;
        });
    }

    static String userKey(String username) {
        return "user:" + (username == null ? "" : username.trim().toLowerCase(Locale.ROOT));
    }

    static String addressKey(HttpServletRequest request) {
        return "ip:" + clientAddress(request);
    }

    static String clientAddress(HttpServletRequest request) {
        String cloudflare = request.getHeader(CLOUDFLARE_CLIENT_IP_HEADER);
        if (cloudflare != null && !cloudflare.isBlank()) {
            return cloudflare.trim();
        }
        String nginx = request.getHeader(NGINX_CLIENT_IP_HEADER);
        if (nginx != null && !nginx.isBlank()) {
            return nginx.trim();
        }
        return request.getRemoteAddr();
    }

    private static Instant latest(Instant a, Instant b) {
        if (a == null) {
            return b;
        }
        return b == null || a.isAfter(b) ? a : b;
    }

    private static final class Attempts {
        Instant windowStart;
        int failures;
        Instant lastFailure;
        Instant lockedUntil;
        /** How often this key was locked; resets only on a successful login or pruning. */
        int locks;

        boolean expired(Instant now) {
            boolean lockOver = lockedUntil == null || !lockedUntil.isAfter(now);
            return lockOver && (lastFailure == null || lastFailure.isBefore(now.minus(MAX_LOCK)));
        }
    }
}
