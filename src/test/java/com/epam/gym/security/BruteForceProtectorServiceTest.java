package com.epam.gym.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class BruteForceProtectorServiceTest {

    private static final String USER = "Oleh.Liashyk";

    private MutableClock clock;
    private BruteForceProtectorService service;

    @BeforeEach
    void setUp() {
        clock = new MutableClock();
        service = new BruteForceProtectorService(3, 5, clock);
    }

    @Test
    void shouldBlockAfterThreeFailedAttemptsAndResetOnSuccess() {
        assertFalse(service.isBlocked(USER));
        service.loginFailed(USER);
        service.loginFailed(USER);
        assertFalse(service.isBlocked(USER));

        service.loginFailed(USER);
        assertTrue(service.isBlocked(USER));
        assertTrue(service.getRemainingLockSeconds(USER) > 0);

        service.loginSucceeded(USER);
        assertFalse(service.isBlocked(USER));
    }

    @Test
    void publicConstructorShouldWorkWithSystemClock() {
        BruteForceProtectorService real = new BruteForceProtectorService(3, 5);
        real.loginFailed(USER);
        real.loginFailed(USER);
        real.loginFailed(USER);

        assertTrue(real.isBlocked(USER));
    }

    @Test
    void keyShouldBeCaseInsensitive() {
        service.loginFailed("Oleh.Liashyk");
        service.loginFailed("OLEH.LIASHYK");
        service.loginFailed("oleh.liashyk");

        assertTrue(service.isBlocked("oLeH.lIaShYk"));
        assertEquals(1, service.trackedKeys());
    }

    @Test
    void lockShouldExpireAndCounterShouldRestart() {
        service.loginFailed(USER);
        service.loginFailed(USER);
        service.loginFailed(USER);
        assertTrue(service.isBlocked(USER));
        assertEquals(300, service.getRemainingLockSeconds(USER));

        clock.advance(Duration.ofSeconds(100));
        assertEquals(200, service.getRemainingLockSeconds(USER));

        clock.advance(Duration.ofMinutes(5));
        assertFalse(service.isBlocked(USER));
        assertEquals(0, service.getRemainingLockSeconds(USER));

        service.loginFailed(USER);
        assertFalse(service.isBlocked(USER));
    }

    @Test
    void oldFailuresShouldNotAccumulate() {
        service.loginFailed(USER);
        service.loginFailed(USER);

        clock.advance(Duration.ofMinutes(6));
        service.loginFailed(USER);

        assertFalse(service.isBlocked(USER));
    }

    @Test
    void failuresWithinWindowShouldAccumulate() {
        service.loginFailed(USER);
        clock.advance(Duration.ofMinutes(3));
        service.loginFailed(USER);
        clock.advance(Duration.ofMinutes(3));
        service.loginFailed(USER);

        assertTrue(service.isBlocked(USER));
    }

    @Test
    void staleRecordsShouldBeEvicted() {
        service.loginFailed("first.user");
        clock.advance(Duration.ofMinutes(6));
        service.loginFailed("second.user");

        assertEquals(1, service.trackedKeys());
    }

    @Test
    void blankAndNullKeysShouldBeIgnored() {
        service.loginFailed(null);
        service.loginFailed("  ");
        service.loginSucceeded(null);

        assertFalse(service.isBlocked(null));
        assertFalse(service.isBlocked(" "));
        assertEquals(0, service.getRemainingLockSeconds(null));
        assertEquals(0, service.trackedKeys());
    }

    @Test
    void unknownUserShouldNotBeBlocked() {
        assertFalse(service.isBlocked("Nobody"));
        assertEquals(0, service.getRemainingLockSeconds("Nobody"));
    }

    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-12-18T10:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}