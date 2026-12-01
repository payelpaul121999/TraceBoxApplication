package com.tracebox.inventory.auth;

import com.tracebox.inventory.common.exception.TooManyLoginAttemptsException;
import com.tracebox.inventory.config.SecurityProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoginAttemptServiceTest {

    static class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T00:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    MutableClock clock;
    LoginAttemptService service;
    final String key = LoginAttemptService.key("User@Test.com", "10.0.0.1");

    @BeforeEach
    void setUp() {
        clock = new MutableClock();
        service = new LoginAttemptService(new SecurityProperties(3, 10), clock);
    }

    @Test
    void belowTheLimit_loginsAreStillAllowed() {
        service.recordFailure(key);
        service.recordFailure(key);

        assertThatCode(() -> service.assertNotLocked(key)).doesNotThrowAnyException();
    }

    @Test
    void reachingTheLimit_locksWithRetryAfter() {
        for (int i = 0; i < 3; i++) {
            service.recordFailure(key);
        }

        assertThatThrownBy(() -> service.assertNotLocked(key))
                .isInstanceOfSatisfying(TooManyLoginAttemptsException.class,
                        ex -> assertThat(ex.getRetryAfterSeconds()).isBetween(1L, 601L));
    }

    @Test
    void lockExpiresAfterTheConfiguredDuration() {
        for (int i = 0; i < 3; i++) {
            service.recordFailure(key);
        }
        clock.advance(Duration.ofMinutes(10).plusSeconds(1));

        assertThatCode(() -> service.assertNotLocked(key)).doesNotThrowAnyException();
    }

    @Test
    void successfulLogin_resetsTheCounter() {
        service.recordFailure(key);
        service.recordFailure(key);
        service.recordSuccess(key);
        service.recordFailure(key);
        service.recordFailure(key);

        assertThatCode(() -> service.assertNotLocked(key)).doesNotThrowAnyException();
    }

    @Test
    void keyIsPerEmailAndIp_andEmailIsCaseInsensitive() {
        for (int i = 0; i < 3; i++) {
            service.recordFailure(key);
        }

        assertThatCode(() -> service.assertNotLocked(LoginAttemptService.key("user@test.com", "10.0.0.2")))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> service.assertNotLocked(LoginAttemptService.key("user@test.com", "10.0.0.1")))
                .isInstanceOf(TooManyLoginAttemptsException.class);
    }
}
