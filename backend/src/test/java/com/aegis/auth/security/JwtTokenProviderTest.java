package com.aegis.auth.security;

import com.aegis.user.entity.Role;
import com.aegis.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("JwtTokenProvider Unit Tests")
class JwtTokenProviderTest {

    private static final String TEST_SECRET = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private static final long EXPIRATION_MS = 3600000L; // 1 hour

    private JwtTokenProvider tokenProvider;
    private User testUser;

    @BeforeEach
    void setUp() {
        tokenProvider = new JwtTokenProvider(TEST_SECRET, EXPIRATION_MS);

        testUser = User.builder()
                .id(42L)
                .email("alice@example.com")
                .fullName("Alice Wonderland")
                .role(Role.ROLE_USER)
                .build();
    }

    @Test
    @DisplayName("7. JWT generation and validation: should generate valid token and extract claims")
    void shouldGenerateAndValidateTokenSuccessfully() {
        String token = tokenProvider.generateTokenFromUser(testUser);

        assertNotNull(token);
        assertFalse(token.isEmpty());
        assertTrue(tokenProvider.validateToken(token));

        assertEquals("alice@example.com", tokenProvider.getEmailFromToken(token));
        assertEquals(42L, tokenProvider.getUserIdFromToken(token));
        assertEquals(Role.ROLE_USER, tokenProvider.getRoleFromToken(token));
    }

    @Test
    @DisplayName("8a. Expired JWT rejection: should reject token when expired")
    void shouldRejectExpiredToken() {
        // Create token provider with 1 ms expiration (effectively immediate)
        JwtTokenProvider shortLivedProvider = new JwtTokenProvider(TEST_SECRET, -1000L);
        String expiredToken = shortLivedProvider.generateTokenFromUser(testUser);

        assertFalse(tokenProvider.validateToken(expiredToken));
    }

    @Test
    @DisplayName("8b. Invalid JWT rejection: should reject tampered or malformed token")
    void shouldRejectMalformedOrTamperedToken() {
        String validToken = tokenProvider.generateTokenFromUser(testUser);
        String tamperedToken = validToken.substring(0, validToken.length() - 5) + "xyz12";

        assertFalse(tokenProvider.validateToken(tamperedToken));
        assertFalse(tokenProvider.validateToken("not.a.valid.jwt.token"));
        assertFalse(tokenProvider.validateToken(""));
        assertFalse(tokenProvider.validateToken(null));
    }
}

