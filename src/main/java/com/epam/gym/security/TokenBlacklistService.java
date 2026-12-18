package com.epam.gym.security;

import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class TokenBlacklistService {

    private final Map<String, Long> blacklistedTokens = new ConcurrentHashMap<>();

    public void blacklist(String token, Date expiration) {
        if (token == null || token.isBlank()) {
            return;
        }
        long expiryMs = expiration != null ? expiration.getTime() : System.currentTimeMillis();
        blacklistedTokens.put(token, expiryMs);
        cleanupExpired();
    }

    public boolean isBlacklisted(String token) {
        Long expiryMs = blacklistedTokens.get(token);
        if (expiryMs == null) {
            return false;
        }
        if (expiryMs <= System.currentTimeMillis()) {
            blacklistedTokens.remove(token);
            return false;
        }
        return true;
    }

    private void cleanupExpired() {
        long now = System.currentTimeMillis();
        blacklistedTokens.entrySet().removeIf(entry -> entry.getValue() <= now);
    }
}
