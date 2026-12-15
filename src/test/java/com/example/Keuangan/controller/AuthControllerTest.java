package com.example.Keuangan.controller;

import com.example.Keuangan.entity.User;
import com.example.Keuangan.repository.UserRepository;
import com.example.Keuangan.service.TokenBlacklistService;
import com.example.Keuangan.config.JwtTokenProvider;
import com.example.Keuangan.config.JwtProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = AuthController.class, excludeAutoConfiguration = {
        org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration.class,
        org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration.class,
        org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration.class,
        org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration.class
})
class AuthControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    UserRepository userRepository;

    @MockitoBean
    JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    JwtProperties jwtProperties;

    @MockitoBean
    TokenBlacklistService tokenBlacklistService;

    private User testUser;

    @BeforeEach
    void setUp() {
        testUser = new User();
        testUser.setId(1L);
        testUser.setUsername("testuser");
        testUser.setEmail("test@example.com");
        testUser.setPassword("hashedPassword");

        when(jwtProperties.getExpirationMs()).thenReturn(3600000L);
        when(jwtProperties.getRefreshExpirationMs()).thenReturn(86400000L);
        when(jwtTokenProvider.getAccessTokenExpirationMs()).thenReturn(3600000L);
    }

    @Test
    void refresh_shouldReturnNewTokens() throws Exception {
        when(tokenBlacklistService.consumeRefreshToken(eq("valid-refresh-token"), anyLong())).thenReturn(true, false);
        when(jwtTokenProvider.validateRefreshToken("valid-refresh-token")).thenReturn(true);
        when(jwtTokenProvider.getUsernameFromToken("valid-refresh-token")).thenReturn("testuser");
        when(userRepository.findActiveMember("testuser")).thenReturn(Optional.of(testUser));
        when(jwtTokenProvider.generateToken(testUser)).thenReturn("new-access-token");
        when(jwtTokenProvider.generateRefreshToken(testUser)).thenReturn("new-refresh-token");

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("Authorization", "Bearer valid-refresh-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("new-access-token"))
                .andExpect(jsonPath("$.refreshToken").value("new-refresh-token"));
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("Authorization", "Bearer valid-refresh-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logout_shouldReturnOk() throws Exception {
        when(jwtTokenProvider.validateToken("access-token")).thenReturn(true);
        when(jwtTokenProvider.getUsernameFromToken("access-token")).thenReturn("testuser");
        when(userRepository.findActiveMember("testuser")).thenReturn(Optional.of(testUser));
        doNothing().when(tokenBlacklistService).blacklistToken(anyString(), anyLong());

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer access-token"))
                .andExpect(status().isOk())
                .andExpect(content().string("Logout berhasil"));
    }
}
