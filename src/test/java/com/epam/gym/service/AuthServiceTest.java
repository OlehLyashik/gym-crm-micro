package com.epam.gym.service;

import com.epam.gym.actuator.GymMetricsService;
import com.epam.gym.dao.UserDao;
import com.epam.gym.entity.User;
import com.epam.gym.exception.AccountLockedException;
import com.epam.gym.exception.AuthenticationException;
import com.epam.gym.security.BruteForceProtectorService;
import com.epam.gym.security.JwtService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String SECRET = "Y3VzdG9tLWd5bS1jcm0tc2VjcmV0LWtleS1mb3Itand0LXNpZ25pbmctMjAyNi1zZWN1cmU=";

    @Mock private UserDao userDao;
    @Mock private AuthenticationManager authenticationManager;

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private SimpleMeterRegistry meterRegistry;
    private JwtService jwtService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        jwtService = new JwtService(SECRET, 60_000L);
        authService = new AuthService(
                userDao, passwordEncoder, new GymMetricsService(meterRegistry),
                new BruteForceProtectorService(3, 5), jwtService, authenticationManager
        );
    }

    private Authentication authenticated(String username) {
        return new UsernamePasswordAuthenticationToken(
                username, null, List.of(new SimpleGrantedAuthority("ROLE_TRAINEE")));
    }

    private double authFailures() {
        return meterRegistry.get("gym_auth_failures_total").counter().count();
    }

    @Test
    void login_shouldIssueJwtForCanonicalUsername() {
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenReturn(authenticated("Oleh.Liashyk"));

        String token = authService.login("oleh.liashyk", "secret1234");

        assertTrue(jwtService.isTokenValid(token));
        assertEquals("Oleh.Liashyk", jwtService.extractUsername(token));
    }

    @Test
    void login_shouldLockAfterThreeFailures() {
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new BadCredentialsException("bad"));

        for (int i = 0; i < 3; i++) {
            assertThrows(AuthenticationException.class, () -> authService.login("Oleh.Liashyk", "wrong"));
        }
        assertThrows(AccountLockedException.class, () -> authService.login("Oleh.Liashyk", "secret1234"));

        verify(authenticationManager, times(3)).authenticate(any(Authentication.class));
        assertEquals(3.0, authFailures());
    }

    @Test
    void login_shouldLockRegardlessOfUsernameCase() {
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new BadCredentialsException("bad"));

        assertThrows(AuthenticationException.class, () -> authService.login("Oleh.Liashyk", "wrong"));
        assertThrows(AuthenticationException.class, () -> authService.login("OLEH.LIASHYK", "wrong"));
        assertThrows(AuthenticationException.class, () -> authService.login("oleh.liashyk", "wrong"));

        assertThrows(AccountLockedException.class, () -> authService.login("OlEh.LiAsHyK", "secret1234"));
    }

    @Test
    void login_shouldReportDisabledAccountAsInvalidCredentials() {
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new DisabledException("disabled"));

        AuthenticationException ex = assertThrows(AuthenticationException.class,
                () -> authService.login("Oleh.Liashyk", "secret1234"));

        assertEquals("Invalid username or password", ex.getMessage());
    }

    @Test
    void changePassword_shouldHashNewPassword() {
        User user = new User("Oleh", "Liashyk", "Oleh.Liashyk", passwordEncoder.encode("oldPass"), true);
        when(userDao.findByUsername("Oleh.Liashyk")).thenReturn(Optional.of(user));

        authService.changePassword("Oleh.Liashyk", "oldPass", "newPass123");

        assertNotEquals("newPass123", user.getPassword());
        assertTrue(passwordEncoder.matches("newPass123", user.getPassword()));
        assertFalse(passwordEncoder.matches("oldPass", user.getPassword()));
    }

    @Test
    void changePassword_shouldRejectWrongOldPasswordUnknownUserAndInactiveUser() {
        User user = new User("Oleh", "Liashyk", "Oleh.Liashyk", passwordEncoder.encode("oldPass"), true);
        User inactive = new User("Jane", "Roe", "Jane.Roe", passwordEncoder.encode("oldPass"), false);
        when(userDao.findByUsername("Oleh.Liashyk")).thenReturn(Optional.of(user));
        when(userDao.findByUsername("Jane.Roe")).thenReturn(Optional.of(inactive));
        when(userDao.findByUsername("Ghost")).thenReturn(Optional.empty());

        assertThrows(AuthenticationException.class,
                () -> authService.changePassword("Oleh.Liashyk", "wrong", "newPass"));
        assertThrows(AuthenticationException.class,
                () -> authService.changePassword("Ghost", "oldPass", "newPass"));
        assertThrows(AuthenticationException.class,
                () -> authService.changePassword("Jane.Roe", "oldPass", "newPass"));

        assertTrue(passwordEncoder.matches("oldPass", user.getPassword()));
        assertEquals(3.0, authFailures());
    }
}