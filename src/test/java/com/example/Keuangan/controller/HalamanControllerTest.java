package com.example.Keuangan.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = HalamanController.class, excludeAutoConfiguration = {
        org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration.class,
        org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration.class,
        org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration.class,
        org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration.class
})
class HalamanControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    com.example.Keuangan.config.JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    com.example.Keuangan.config.JwtProperties jwtProperties;

    @MockitoBean
    com.example.Keuangan.service.TokenBlacklistService tokenBlacklistService;

    @MockitoBean
    com.example.Keuangan.repository.UserRepository userRepository;

    @MockitoBean
    com.example.Keuangan.service.UserService userService;

    @Test
    void dashboard_shouldReturnDashboardView() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard"));
    }
}