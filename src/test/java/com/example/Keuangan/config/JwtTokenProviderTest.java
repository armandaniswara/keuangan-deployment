package com.example.Keuangan.config;

import com.example.Keuangan.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.*;

class JwtTokenProviderTest {

    private JwtTokenProvider jwtTokenProvider;
    private JwtProperties jwtProperties;
    private User testUser;

    @BeforeEach
    void setUp() {
        jwtProperties = mock(JwtProperties.class);
        when(jwtProperties.getSecret()).thenReturn("test-secret-key-which-is-at-least-32-chars-long");
        when(jwtProperties.getExpirationMs()).thenReturn(3600000L); // 1 hour
        when(jwtProperties.getRefreshExpirationMs()).thenReturn(86400000L); // 24 hours

        jwtTokenProvider = new JwtTokenProvider(jwtProperties);

        testUser = new User();
        testUser.setId(1L);
        testUser.setUsername("testuser");
        testUser.setPassword("password");
    }

    @Test
    void generateToken_shouldCreateValidToken() {
        String token = jwtTokenProvider.generateToken(testUser);

        assertThat(token).isNotNull();
        assertThat(token.split("\\.")).hasSize(3); // JWT has 3 parts
    }

    @Test
    void generateRefreshToken_shouldCreateValidToken() {
        String token = jwtTokenProvider.generateRefreshToken(testUser);

        assertThat(token).isNotNull();
        assertThat(token.split("\\.")).hasSize(3);
    }

    @Test
    void getUsernameFromToken_shouldReturnUsername() {
        String token = jwtTokenProvider.generateToken(testUser);

        String username = jwtTokenProvider.getUsernameFromToken(token);

        assertThat(username).isEqualTo("testuser");
    }

    @Test
    void getUserIdFromToken_shouldReturnUserId() {
        String token = jwtTokenProvider.generateToken(testUser);

        Long userId = jwtTokenProvider.getUserIdFromToken(token);

        assertThat(userId).isEqualTo(1L);
    }

    @Test
    void isTokenExpired_shouldReturnFalseForValidToken() {
        String token = jwtTokenProvider.generateToken(testUser);

        boolean expired = jwtTokenProvider.isTokenExpired(token);

        assertThat(expired).isFalse();
    }

    @Test
    void validateToken_shouldReturnTrueForValidToken() {
        String token = jwtTokenProvider.generateToken(testUser);

        boolean valid = jwtTokenProvider.validateToken(token);

        assertThat(valid).isTrue();
    }

    @Test
    void validateToken_shouldReturnFalseForInvalidToken() {
        boolean valid = jwtTokenProvider.validateToken("invalid.token.string");

        assertThat(valid).isFalse();
    }

    @Test
    void validateToken_withUser_shouldReturnTrueWhenMatches() {
        String token = jwtTokenProvider.generateToken(testUser);

        boolean valid = jwtTokenProvider.validateToken(token, testUser);

        assertThat(valid).isTrue();
    }

    @Test
    void validateToken_withUser_shouldReturnFalseWhenUsernameMismatch() {
        User otherUser = new User();
        otherUser.setId(2L);
        otherUser.setUsername("otheruser");

        String token = jwtTokenProvider.generateToken(testUser);

        boolean valid = jwtTokenProvider.validateToken(token, otherUser);

        assertThat(valid).isFalse();
    }

    @Test
    void getAccessTokenExpirationMs_shouldReturnConfiguredValue() {
        long expiration = jwtTokenProvider.getAccessTokenExpirationMs();

        assertThat(expiration).isEqualTo(3600000L);
    }

    @Test
    void getRefreshTokenExpirationMs_shouldReturnConfiguredValue() {
        long expiration = jwtTokenProvider.getRefreshTokenExpirationMs();

        assertThat(expiration).isEqualTo(86400000L);
    }

    @Test
    void getExpirationDateFromToken_shouldReturnFutureDate() {
        String token = jwtTokenProvider.generateToken(testUser);

        Date expiration = jwtTokenProvider.getExpirationDateFromToken(token);

        assertThat(expiration).isAfter(new Date());
    }

    @Test
    void tokensAreNotInterchangeable() {
        var refresh = jwtTokenProvider.generateRefreshToken(testUser);
        var access = jwtTokenProvider.generateToken(testUser);
        assertFalse(jwtTokenProvider.validateToken(refresh));
        assertFalse(jwtTokenProvider.validateRefreshToken(access));
        assertTrue(jwtTokenProvider.validateRefreshToken(refresh));
    }

    @Test
    void rejectsWrongSignatureAndExpiredSession() {
        String token = jwtTokenProvider.generateToken(testUser);
        when(jwtProperties.getSecret()).thenReturn("different-test-key-with-at-least-32-characters");
        assertFalse(new JwtTokenProvider(jwtProperties).validateToken(token));
        when(jwtProperties.getExpirationMs()).thenReturn(-1000L);
        assertFalse(jwtTokenProvider.validateToken(jwtTokenProvider.generateToken(testUser)));
    }
}
