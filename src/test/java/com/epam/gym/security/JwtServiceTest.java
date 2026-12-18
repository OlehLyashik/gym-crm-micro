package com.epam.gym.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    private static final String SECRET = "Y3VzdG9tLWd5bS1jcm0tc2VjcmV0LWtleS1mb3Itand0LXNpZ25pbmctMjAyNi1zZWN1cmU=";

    @Test
    void shouldGenerateAndValidateJwtToken() {
        JwtService jwtService = new JwtService(SECRET, 60_000L);
        String token = jwtService.generateToken("Oleh.Liashyk", "ROLE_TRAINEE");

        assertTrue(jwtService.isTokenValid(token));
        assertEquals("Oleh.Liashyk", jwtService.extractUsername(token));
        assertFalse(jwtService.isTokenValid("invalid.token.value"));
    }
}
