package com.example.Keuangan.security;

import com.example.Keuangan.entity.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CurrentUserTest {

    private CurrentUser currentUser;
    private SecurityContext originalContext;

    @BeforeEach
    void setUp() {
        currentUser = new CurrentUser();
        originalContext = SecurityContextHolder.getContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.setContext(originalContext);
    }

    private Authentication authenticated(User principal) {
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }

    private Authentication unauthenticated() {
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("user", "pass");
        auth.setAuthenticated(false);
        return auth;
    }

    @Test
    void getUser_shouldReturnNullWhenNoAuthentication() {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        SecurityContextHolder.setContext(context);

        User user = currentUser.getUser();

        assertThat(user).isNull();
    }

    @Test
    void getUser_shouldReturnNullWhenNotAuthenticated() {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(unauthenticated());
        SecurityContextHolder.setContext(context);

        User user = currentUser.getUser();

        assertThat(user).isNull();
    }

    @Test
    void getUser_shouldReturnNullWhenAnonymousUser() {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        Authentication auth = new UsernamePasswordAuthenticationToken("anonymousUser", "pass", List.of());
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);

        User user = currentUser.getUser();

        assertThat(user).isNull();
    }

    @Test
    void getUser_shouldReturnUserWhenAuthenticated() {
        User testUser = new User();
        testUser.setId(1L);
        testUser.setUsername("testuser");

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authenticated(testUser));
        SecurityContextHolder.setContext(context);

        User user = currentUser.getUser();

        assertThat(user).isEqualTo(testUser);
    }

    @Test
    void getUserId_shouldReturnNullWhenUserIsNull() {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(unauthenticated());
        SecurityContextHolder.setContext(context);

        Long userId = currentUser.getUserId();

        assertThat(userId).isNull();
    }

    @Test
    void getUserId_shouldReturnIdWhenAuthenticated() {
        User testUser = new User();
        testUser.setId(42L);
        testUser.setUsername("testuser");

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authenticated(testUser));
        SecurityContextHolder.setContext(context);

        Long userId = currentUser.getUserId();

        assertThat(userId).isEqualTo(42L);
    }

    @Test
    void isAuthenticated_shouldReturnFalseWhenNoUser() {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(unauthenticated());
        SecurityContextHolder.setContext(context);

        boolean authenticated = currentUser.isAuthenticated();

        assertThat(authenticated).isFalse();
    }

    @Test
    void isAuthenticated_shouldReturnTrueWhenUserExists() {
        User testUser = new User();
        testUser.setId(1L);
        testUser.setUsername("testuser");

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authenticated(testUser));
        SecurityContextHolder.setContext(context);

        boolean authenticated = currentUser.isAuthenticated();

        assertThat(authenticated).isTrue();
    }
}