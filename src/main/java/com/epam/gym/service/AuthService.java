package com.epam.gym.service;

import com.epam.gym.actuator.GymMetricsService;
import com.epam.gym.dao.UserDao;
import com.epam.gym.entity.User;
import com.epam.gym.exception.AccountLockedException;
import com.epam.gym.exception.AuthenticationException;
import com.epam.gym.security.BruteForceProtectorService;
import com.epam.gym.security.JwtService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final String DEFAULT_ROLE = "ROLE_USER";

    private final UserDao userDao;
    private final PasswordEncoder passwordEncoder;
    private final GymMetricsService metricsService;
    private final BruteForceProtectorService bruteForceProtector;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;

    public AuthService(
            UserDao userDao,
            PasswordEncoder passwordEncoder,
            GymMetricsService metricsService,
            BruteForceProtectorService bruteForceProtector,
            JwtService jwtService,
            AuthenticationManager authenticationManager
    ) {
        this.userDao = userDao;
        this.passwordEncoder = passwordEncoder;
        this.metricsService = metricsService;
        this.bruteForceProtector = bruteForceProtector;
        this.jwtService = jwtService;
        this.authenticationManager = authenticationManager;
    }

    public String hashPassword(String rawPassword) {
        return passwordEncoder.encode(rawPassword);
    }

    @Transactional(readOnly = true)
    public String login(String username, String password) {
        if (bruteForceProtector.isBlocked(username)) {
            long seconds = bruteForceProtector.getRemainingLockSeconds(username);
            throw new AccountLockedException(
                    "User account is temporarily locked due to too many failed attempts. Try again in " + seconds + " seconds."
            );
        }

        Authentication authentication;
        try {
            // Spring Security does the work: CustomUserDetailsService + DaoAuthenticationProvider
            // (BCrypt check, disabled-account check).
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(username, password));
        } catch (org.springframework.security.core.AuthenticationException ex) {
            // BadCredentialsException, DisabledException, ... are all reported identically.
            throw failLogin(username);
        }

        String canonicalUsername = authentication.getName();
        String role = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .findFirst()
                .orElse(DEFAULT_ROLE);

        bruteForceProtector.loginSucceeded(username);
        log.info("User {} logged in successfully with role {}", canonicalUsername, role);
        return jwtService.generateToken(canonicalUsername, role);
    }

    @Transactional
    public void changePassword(String username, String oldPassword, String newPassword) {
        User user = userDao.findByUsername(username)
                .orElseThrow(() -> {
                    metricsService.incrementAuthFailures();
                    return new AuthenticationException("Invalid username or password");
                });
        if (!Boolean.TRUE.equals(user.getIsActive()) || !matchesPassword(oldPassword, user.getPassword())) {
            metricsService.incrementAuthFailures();
            throw new AuthenticationException("Invalid username or old password");
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        log.info("Password updated for user: {}", username);
    }

    private AuthenticationException failLogin(String username) {
        bruteForceProtector.loginFailed(username);
        metricsService.incrementAuthFailures();
        log.warn("Login failed for user: {}", username);
        return new AuthenticationException("Invalid username or password");
    }

    private boolean matchesPassword(String rawPassword, String storedPassword) {
        if (rawPassword == null || storedPassword == null) {
            return false;
        }
        return passwordEncoder.matches(rawPassword, storedPassword);
    }
}