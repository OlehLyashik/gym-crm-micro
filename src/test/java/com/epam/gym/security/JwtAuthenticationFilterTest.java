package com.epam.gym.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    @Mock private JwtService jwtService;
    @Mock private TokenBlacklistService tokenBlacklistService;
    @Mock private UserDetailsService userDetailsService;

    private JwtAuthenticationFilter filter;
    private MockHttpServletRequest request;
    private MockHttpServletResponse response;
    private MockFilterChain chain;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        filter = new JwtAuthenticationFilter(jwtService, tokenBlacklistService, userDetailsService);
        request = new MockHttpServletRequest("GET", "/api/v1/training-types");
        response = new MockHttpServletResponse();
        chain = new MockFilterChain();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void bearer(String token) {
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private UserDetails userDetails(String username, boolean enabled) {
        return User.builder()
                .username(username)
                .password("hashed")
                .disabled(!enabled)
                .authorities(new SimpleGrantedAuthority("ROLE_TRAINEE"))
                .build();
    }

    @Test
    void shouldPassThroughWhenNoAuthorizationHeader() throws Exception {
        filter.doFilter(request, response, chain);

        assertNotNull(chain.getRequest());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(jwtService, tokenBlacklistService, userDetailsService);
    }

    @Test
    void shouldPassThroughWhenHeaderIsNotBearer() throws Exception {
        request.addHeader(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwYXNz");

        filter.doFilter(request, response, chain);

        assertNotNull(chain.getRequest());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(jwtService, tokenBlacklistService, userDetailsService);
    }

    @Test
    void shouldPassThroughWhenBearerTokenIsEmpty() throws Exception {
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer ");

        filter.doFilter(request, response, chain);

        assertNotNull(chain.getRequest());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(jwtService, tokenBlacklistService, userDetailsService);
    }

    @Test
    void shouldNotAuthenticateBlacklistedToken() throws Exception {
        bearer("revoked");
        when(tokenBlacklistService.isBlacklisted("revoked")).thenReturn(true);

        filter.doFilter(request, response, chain);

        assertNotNull(chain.getRequest());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(userDetailsService);
    }

    @Test
    void shouldNotAuthenticateInvalidToken() throws Exception {
        bearer("garbage");
        when(jwtService.isTokenValid("garbage")).thenReturn(false);

        filter.doFilter(request, response, chain);

        assertNotNull(chain.getRequest());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(userDetailsService);
    }

    @Test
    void shouldAuthenticateValidTokenOfEnabledUser() throws Exception {
        bearer("good");
        when(jwtService.isTokenValid("good")).thenReturn(true);
        when(jwtService.extractUsername("good")).thenReturn("Oleh.Liashyk");
        when(userDetailsService.loadUserByUsername("Oleh.Liashyk"))
                .thenReturn(userDetails("Oleh.Liashyk", true));

        filter.doFilter(request, response, chain);

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(authentication);
        assertTrue(authentication.isAuthenticated());
        assertEquals("Oleh.Liashyk", authentication.getName());
        assertTrue(authentication.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_TRAINEE")));
        assertNotNull(authentication.getDetails());
        assertNotNull(chain.getRequest());
    }

    @Test
    void shouldNotAuthenticateDisabledUser() throws Exception {
        bearer("good");
        when(jwtService.isTokenValid("good")).thenReturn(true);
        when(jwtService.extractUsername("good")).thenReturn("Oleh.Liashyk");
        when(userDetailsService.loadUserByUsername("Oleh.Liashyk"))
                .thenReturn(userDetails("Oleh.Liashyk", false));

        filter.doFilter(request, response, chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNotNull(chain.getRequest());
    }

    @Test
    void shouldStayUnauthenticatedWhenTokenOwnerWasDeleted() {
        bearer("good");
        when(jwtService.isTokenValid("good")).thenReturn(true);
        when(jwtService.extractUsername("good")).thenReturn("Ghost.User");
        when(userDetailsService.loadUserByUsername("Ghost.User"))
                .thenThrow(new UsernameNotFoundException("User not found: Ghost.User"));

        assertDoesNotThrow(() -> filter.doFilter(request, response, chain));

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNotNull(chain.getRequest());
    }

    @Test
    void shouldKeepExistingAuthentication() throws Exception {
        UsernamePasswordAuthenticationToken existing =
                new UsernamePasswordAuthenticationToken("already.there", null, List.of());
        SecurityContextHolder.getContext().setAuthentication(existing);
        bearer("good");
        when(jwtService.isTokenValid("good")).thenReturn(true);

        filter.doFilter(request, response, chain);

        assertSame(existing, SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(userDetailsService);
        verify(jwtService, never()).extractUsername(any());
    }
}