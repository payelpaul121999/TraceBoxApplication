package com.tracebox.inventory.auth;

import com.tracebox.inventory.common.exception.TooManyLoginAttemptsException;
import com.tracebox.inventory.config.SecurityProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory brute-force protection for /auth/login. After N failed attempts for the same
 * email + client IP within the window, further attempts get HTTP 429 until the lock expires.
 * The key includes the IP so a stranger cannot lock a real user out from another network.
 * State is per application instance; run behind a shared store (e.g. Redis) if you scale out.
 */
@Service
public class LoginAttemptService {

    private static final int MAX_TRACKED_KEYS = 100_000;

    private static final class Attempt {
        int failures;
        Instant windowStart;
        Instant lockedUntil;

        Attempt(Instant windowStart) {
            this.windowStart = windowStart;
        }
    }

    private final SecurityProperties properties;
    private final Clock clock;
    private final ConcurrentHashMap<String, Attempt> attempts = new ConcurrentHashMap<>();

    public LoginAttemptService(SecurityProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public static String key(String email, String clientIp) {
        return email.trim().toLowerCase() + "|" + clientIp;
    }

    /** Throws TooManyLoginAttemptsException while the key is locked. */
    public void assertNotLocked(String key) {
        Attempt attempt = attempts.get(key);
        if (attempt == null) {
            return;
        }
        synchronized (attempt) {
            if (attempt.lockedUntil == null) {
                return;
            }
            Instant now = clock.instant();
            if (now.isBefore(attempt.lockedUntil)) {
                long remaining = Duration.between(now, attempt.lockedUntil).toSeconds() + 1;
                throw new TooManyLoginAttemptsException(remaining);
            }
            attempts.remove(key, attempt);      // lock expired: start fresh
        }
    }

    public void recordFailure(String key) {
        if (!attempts.containsKey(key) && attempts.size() >= MAX_TRACKED_KEYS) {
            purgeExpired();
            if (attempts.size() >= MAX_TRACKED_KEYS) {
                return;                          // memory guard: stop tracking new keys
            }
        }
        Instant now = clock.instant();
        Duration window = Duration.ofMinutes(properties.loginLockMinutes());
        Attempt attempt = attempts.computeIfAbsent(key, k -> new Attempt(now));
        synchronized (attempt) {
            if (now.isAfter(attempt.windowStart.plus(window))) {
                attempt.windowStart = now;
                attempt.failures = 0;
                attempt.lockedUntil = null;
            }
            attempt.failures++;
            if (attempt.failures >= properties.loginMaxAttempts()) {
                attempt.lockedUntil = now.plus(window);
            }
        }
    }

    public void recordSuccess(String key) {
        attempts.remove(key);
    }

    /** Drops entries whose window/lock has ended so the map cannot grow without bound. */
    @Scheduled(fixedDelay = 600_000)
    public void purgeExpired() {
        Instant now = clock.instant();
        Duration window = Duration.ofMinutes(properties.loginLockMinutes());
        attempts.entrySet().removeIf(entry -> {
            Attempt a = entry.getValue();
            synchronized (a) {
                Instant end = a.lockedUntil != null ? a.lockedUntil : a.windowStart.plus(window);
                return now.isAfter(end);
            }
        });
    }
}
