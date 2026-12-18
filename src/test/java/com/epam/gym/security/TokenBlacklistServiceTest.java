package com.epam.gym.security;

import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;

class TokenBlacklistServiceTest {

    @Test
    void shouldBlacklistValidTokenAndIgnoreExpired() {
        TokenBlacklistService service = new TokenBlacklistService();
        service.blacklist("token-active", new Date(System.currentTimeMillis() + 60_000L));
        service.blacklist("token-expired", new Date(System.currentTimeMillis() - 1000L));

        assertTrue(service.isBlacklisted("token-active"));
        assertFalse(service.isBlacklisted("token-expired"));
        assertFalse(service.isBlacklisted("unknown-token"));
    }
}
