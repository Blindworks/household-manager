package com.household.manager.security;

import com.household.manager.exception.TooManyRequestsException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoginAttemptLimiterTest {

    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-12T07:00:00Z"));
    private final Clock clock = new Clock() {
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now.get(); }
    };
    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(clock);

    private static MockHttpServletRequest from(String ip) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("CF-Connecting-IP", ip);
        return request;
    }

    @Test
    void sperrtNachFuenfFehlversuchenDenNutzer() {
        for (int i = 0; i < LoginAttemptLimiter.MAX_FAILURES; i++) {
            limiter.recordFailure("Bene", from("10.0.0." + i));
        }
        assertThatThrownBy(() -> limiter.checkAllowed("bene", from("10.0.0.99")))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void sperrtNachFuenfFehlversuchenDieAdresse() {
        for (int i = 0; i < LoginAttemptLimiter.MAX_FAILURES; i++) {
            limiter.recordFailure("user" + i, from("1.2.3.4"));
        }
        assertThatThrownBy(() -> limiter.checkAllowed("other", from("1.2.3.4")))
                .isInstanceOf(TooManyRequestsException.class);
        assertThatCode(() -> limiter.checkAllowed("other", from("5.6.7.8"))).doesNotThrowAnyException();
    }

    @Test
    void sperreLaeuftAb() {
        for (int i = 0; i < LoginAttemptLimiter.MAX_FAILURES; i++) {
            limiter.recordFailure("bene", from("1.2.3.4"));
        }
        now.set(now.get().plus(LoginAttemptLimiter.LOCK).plusSeconds(1));
        assertThatCode(() -> limiter.checkAllowed("bene", from("1.2.3.4"))).doesNotThrowAnyException();
    }

    @Test
    void erfolgSetztZaehlerZurueck() {
        for (int i = 0; i < LoginAttemptLimiter.MAX_FAILURES - 1; i++) {
            limiter.recordFailure("bene", from("1.2.3.4"));
        }
        limiter.recordSuccess("bene", from("1.2.3.4"));
        limiter.recordFailure("bene", from("1.2.3.4"));
        assertThatCode(() -> limiter.checkAllowed("bene", from("1.2.3.4"))).doesNotThrowAnyException();
    }

    @Test
    void alteFehlversucheAusserhalbDesFenstersZaehlenNicht() {
        for (int i = 0; i < LoginAttemptLimiter.MAX_FAILURES - 1; i++) {
            limiter.recordFailure("bene", from("1.2.3.4"));
        }
        now.set(now.get().plus(LoginAttemptLimiter.WINDOW).plusSeconds(1));
        limiter.recordFailure("bene", from("1.2.3.4"));
        assertThatCode(() -> limiter.checkAllowed("bene", from("1.2.3.4"))).doesNotThrowAnyException();
    }
}
