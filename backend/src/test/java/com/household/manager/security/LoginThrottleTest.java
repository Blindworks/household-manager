package com.household.manager.security;

import com.household.manager.exception.TooManyRequestsException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoginThrottleTest {

    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-22T08:00:00Z"));
    private final Clock clock = new Clock() {
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now.get(); }
    };
    private final LoginThrottle throttle = new LoginThrottle(clock);

    private static MockHttpServletRequest from(String ip) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(LoginThrottle.CLOUDFLARE_CLIENT_IP_HEADER, ip);
        return request;
    }

    private void fail(String user, String ip, int times) {
        for (int i = 0; i < times; i++) {
            throttle.recordFailure(user, from(ip));
        }
    }

    private void advance(Duration d) {
        now.set(now.get().plus(d));
    }

    @Test
    void locksTheNameAfterFiveFailures() {
        fail("sabine", "1.1.1.1", 4);
        assertThatCode(() -> throttle.checkAllowed("sabine", from("1.1.1.1"))).doesNotThrowAnyException();

        fail("sabine", "1.1.1.1", 1);

        assertThatThrownBy(() -> throttle.checkAllowed("Sabine", from("2.2.2.2")))
                .isInstanceOf(TooManyRequestsException.class)
                .hasMessageContaining("15 Minuten");
        assertThatCode(() -> throttle.checkAllowed("benedikt", from("2.2.2.2"))).doesNotThrowAnyException();
    }

    @Test
    void unlocksAfterTheLockAndDoublesTheNextLock() {
        fail("sabine", "1.1.1.1", 5);
        advance(Duration.ofMinutes(16));
        assertThatCode(() -> throttle.checkAllowed("sabine", from("1.1.1.1"))).doesNotThrowAnyException();

        fail("sabine", "1.1.1.1", 5);
        advance(Duration.ofMinutes(16));
        assertThatThrownBy(() -> throttle.checkAllowed("sabine", from("1.1.1.1")))
                .isInstanceOf(TooManyRequestsException.class);
        advance(Duration.ofMinutes(15));
        assertThatCode(() -> throttle.checkAllowed("sabine", from("1.1.1.1"))).doesNotThrowAnyException();
    }

    @Test
    void failuresOutsideTheWindowDoNotAddUp() {
        fail("sabine", "1.1.1.1", 4);
        advance(Duration.ofMinutes(20));
        fail("sabine", "1.1.1.1", 4);
        assertThatCode(() -> throttle.checkAllowed("sabine", from("1.1.1.1"))).doesNotThrowAnyException();
    }

    @Test
    void locksAnAddressThatTriesManyNames() {
        for (int i = 0; i < LoginThrottle.MAX_FAILURES_PER_ADDRESS; i++) {
            throttle.recordFailure("user" + i, from("6.6.6.6"));
        }
        assertThatThrownBy(() -> throttle.checkAllowed("benedikt", from("6.6.6.6")))
                .isInstanceOf(TooManyRequestsException.class);
        assertThatCode(() -> throttle.checkAllowed("benedikt", from("7.7.7.7"))).doesNotThrowAnyException();
    }

    @Test
    void successClearsTheCounters() {
        fail("sabine", "1.1.1.1", 4);
        throttle.recordSuccess("sabine", from("1.1.1.1"));
        fail("sabine", "1.1.1.1", 4);
        assertThatCode(() -> throttle.checkAllowed("sabine", from("1.1.1.1"))).doesNotThrowAnyException();
    }

    @Test
    void prefersTheCloudflareAddressThenNginxThenTheSocket() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("172.18.0.5");
        assertThat(LoginThrottle.clientAddress(request)).isEqualTo("172.18.0.5");
        request.addHeader(LoginThrottle.NGINX_CLIENT_IP_HEADER, "192.168.1.20");
        assertThat(LoginThrottle.clientAddress(request)).isEqualTo("192.168.1.20");
        request.addHeader(LoginThrottle.CLOUDFLARE_CLIENT_IP_HEADER, "203.0.113.9");
        assertThat(LoginThrottle.clientAddress(request)).isEqualTo("203.0.113.9");
    }
}
