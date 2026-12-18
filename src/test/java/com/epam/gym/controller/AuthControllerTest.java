package com.epam.gym.controller;

import com.epam.gym.dto.request.ChangePasswordRequest;
import com.epam.gym.dto.request.LoginRequest;
import com.epam.gym.exception.AccountLockedException;
import com.epam.gym.exception.AuthenticationException;
import com.epam.gym.exception.GlobalExceptionHandler;
import com.epam.gym.service.AuthService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    @Mock private AuthService authService;
    @InjectMocks private AuthController authController;

    private UsernamePasswordAuthenticationToken principal(String username) {
        return new UsernamePasswordAuthenticationToken(username, null, List.of());
    }

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        mockMvc = MockMvcBuilders.standaloneSetup(authController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(objectMapper))
                .build();
    }

    @Test
    void login_shouldReturnExpectedStatuses() throws Exception {
        when(authService.login("Oleh.Liashyk", "secret1234")).thenReturn("jwt-token-123");
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("Oleh.Liashyk", "secret1234"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("jwt-token-123"));

        when(authService.login("Oleh.Liashyk", "wrong")).thenThrow(new AuthenticationException("Invalid"));
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("Oleh.Liashyk", "wrong"))))
                .andExpect(status().isUnauthorized());

        when(authService.login("Oleh.Liashyk", "locked")).thenThrow(new AccountLockedException("Locked"));
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("Oleh.Liashyk", "locked"))))
                .andExpect(status().isLocked());
    }

    @Test
    void changePassword_shouldWorkForTokenOwner() throws Exception {
        ChangePasswordRequest req = new ChangePasswordRequest("Oleh.Liashyk", "oldPass123", "newPass123");

        mockMvc.perform(put("/api/v1/auth/login")
                        .principal(principal("Oleh.Liashyk"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        verify(authService).changePassword("Oleh.Liashyk", "oldPass123", "newPass123");
    }

    @Test
    void changePassword_shouldRejectAnotherUsersPassword() throws Exception {
        ChangePasswordRequest req = new ChangePasswordRequest("Oleh.Liashyk", "guess12345", "newPass123");

        mockMvc.perform(put("/api/v1/auth/login")
                        .principal(principal("Other.User"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());

        verify(authService, never()).changePassword(any(), any(), any());
    }

    @Test
    void changePassword_shouldRejectTooShortNewPassword() throws Exception {
        ChangePasswordRequest req = new ChangePasswordRequest("Oleh.Liashyk", "oldPass123", "short");

        mockMvc.perform(put("/api/v1/auth/login")
                        .principal(principal("Oleh.Liashyk"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("New password must be at least 8 characters"));

        verify(authService, never()).changePassword(any(), any(), any());
    }
}
