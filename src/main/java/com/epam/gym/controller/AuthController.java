package com.epam.gym.controller;

import com.epam.gym.dto.request.ChangePasswordRequest;
import com.epam.gym.dto.request.LoginRequest;
import com.epam.gym.dto.response.TokenResponse;
import com.epam.gym.exception.AccessDeniedException;
import com.epam.gym.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Login, logout, and password management endpoints")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    @Operation(summary = "User login (JWT)", description = "Authenticates a trainee or trainer using username/password and returns a JWT Bearer token")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Authentication successful, JWT returned"),
            @ApiResponse(responseCode = "400", description = "Invalid request body"),
            @ApiResponse(responseCode = "401", description = "Invalid credentials or inactive account"),
            @ApiResponse(responseCode = "423", description = "Account temporarily locked due to brute force protection")
    })
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
        String token = authService.login(request.username(), request.password());
        return ResponseEntity.ok(new TokenResponse(token));
    }

    @PutMapping("/login")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Change password", description = "Changes the password of the authenticated user. The username in the body must match the token owner; the old password is verified before the new one is set")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Password updated successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid request body"),
            @ApiResponse(responseCode = "401", description = "Invalid username or old password"),
            @ApiResponse(responseCode = "403", description = "Attempt to change another user's password")
    })
    public ResponseEntity<Void> changeLogin(
            Authentication authentication,
            @Valid @RequestBody ChangePasswordRequest request
    ) {
        if (!authentication.getName().equals(request.username())) {
            throw new AccessDeniedException("Cannot change another user's password");
        }
        authService.changePassword(request.username(), request.oldPassword(), request.newPassword());
        return ResponseEntity.ok().build();
    }
}
