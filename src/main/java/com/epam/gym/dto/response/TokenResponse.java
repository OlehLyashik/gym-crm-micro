package com.epam.gym.dto.response;

public record TokenResponse(String token, String tokenType) {
    public TokenResponse(String token) {
        this(token, "Bearer");
    }
}
