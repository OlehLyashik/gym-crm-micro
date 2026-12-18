package com.epam.gym.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory brute force protection: {@code maxAttempts} consecutive failures lock the user
 * for {@code lockDuration}. Failures older than the lock duration no longer count, and stale
 * records are evicted so the map cannot grow forever.
 */
@Service
public class BruteForceProtectorService {

    private final int maxAttempts;
    private final Duration lockDuration;
    private final Clock clock;
    private final Map<String, AttemptRecord> attempts = new ConcurrentHashMap<>();

    @Autowired
    public BruteForceProtectorService(
            @Value("${security.brute-force.max-attempts:3}") int maxAttempts,
            @Value("${security.brute-force.lock-duration-minutes:5}") long lockDurationMinutes
    ) {
        this(maxAttempts, lockDurationMinutes, Clock.systemUTC());
    }

    BruteForceProtectorService(int maxAttempts, long lockDurationMinutes, Clock clock) {
        this.maxAttempts = maxAttempts;
        this.lockDuration = Duration.ofMinutes(lockDurationMinutes);
        this.clock = clock;
    }

    public void loginSucceeded(String key) {
        String normalized = normalize(key);
        if (normalized != null) {
            attempts.remove(normalized);
        }
    }

    public void loginFailed(String key) {
        String normalized = normalize(key);
        if (normalized == null) {
            return;
        }
        Instant now = clock.instant();
        removeStale(now);
        attempts.compute(normalized, (k, existing) -> {
            if (existing == null || existing.expired(now, lockDuration)) {
                Instant lockUntil = maxAttempts <= 1 ? now.plus(lockDuration) : null;
                return new AttemptRecord(1, lockUntil, now);
            }
            int newCount = existing.failedCount() + 1;
            Instant lockUntil = existing.lockedUntil();
            if (lockUntil == null && newCount >= maxAttempts) {
                lockUntil = now.plus(lockDuration);
            }
            return new AttemptRecord(newCount, lockUntil, now);
        });
    }

    public boolean isBlocked(String key) {
        String normalized = normalize(key);
        if (normalized == null) {
            return false;
        }
        AttemptRecord record = attempts.get(normalized);
        if (record == null) {
            return false;
        }
        Instant now = clock.instant();
        if (record.lockedUntil() != null && record.lockedUntil().isAfter(now)) {
            return true;
        }
        if (record.expired(now, lockDuration)) {
            attempts.remove(normalized, record);
        }
        return false;
    }

    public long getRemainingLockSeconds(String key) {
        String normalized = normalize(key);
        if (normalized == null) {
            return 0;
        }
        AttemptRecord record = attempts.get(normalized);
        if (record == null || record.lockedUntil() == null) {
            return 0;
        }
        Duration remaining = Duration.between(clock.instant(), record.lockedUntil());
        if (remaining.isNegative() || remaining.isZero()) {
            return 0;
        }
        return remaining.getSeconds() + (remaining.getNano() > 0 ? 1 : 0);
    }

    int trackedKeys() {
        return attempts.size();
    }

    private void removeStale(Instant now) {
        attempts.values().removeIf(record -> record.expired(now, lockDuration));
    }

    private static String normalize(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        return key.trim().toLowerCase(Locale.ROOT);
    }

    private record AttemptRecord(int failedCount, Instant lockedUntil, Instant lastFailure) {

        boolean expired(Instant now, Duration window) {
            if (lockedUntil != null) {
                return !lockedUntil.isAfter(now);
            }
            return !lastFailure.plus(window).isAfter(now);
        }
    }
}