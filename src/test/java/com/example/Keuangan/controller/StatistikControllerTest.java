package com.example.Keuangan.controller;

import com.example.Keuangan.dto.KategoriTotal;
import com.example.Keuangan.service.StatistikService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = StatistikController.class, excludeAutoConfiguration = {
        org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration.class,
        org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration.class,
        org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration.class,
        org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration.class
})
class StatistikControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    StatistikService statistikService;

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
    @WithMockUser(username = "testuser")
    void ringkasan_shouldReturnSummary() throws Exception {
        StatistikService.Ringkasan ringkasan = new StatistikService.Ringkasan(
                new BigDecimal("10000000"),
                new BigDecimal("6000000"),
                new BigDecimal("4000000"),
                new BigDecimal("20000000")
        );
        when(statistikService.ringkasan(any())).thenReturn(ringkasan);

        mockMvc.perform(get("/api/v1/stats/ringkasan")
                        .param("bulan", "2024-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pemasukan").value(10000000))
                .andExpect(jsonPath("$.pengeluaran").value(6000000))
                .andExpect(jsonPath("$.saldoBulananIni").value(4000000))
                .andExpect(jsonPath("$.totalSaldo").value(20000000));
    }

    @Test
    @WithMockUser(username = "testuser")
    void kategori_shouldReturnCategoryBreakdown() throws Exception {
        when(statistikService.pengeluaranPerKategori(any()))
                .thenReturn(List.of(
                        new KategoriTotal("Makanan", new BigDecimal("3000000")),
                        new KategoriTotal("Transport", new BigDecimal("2000000"))
                ));

        mockMvc.perform(get("/api/v1/stats/kategori")
                        .param("bulan", "2024-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].kategori").value("Makanan"))
                .andExpect(jsonPath("$[0].total").value(3000000));
    }

    @Test
    @WithMockUser(username = "testuser")
    void bulanan_shouldReturnMonthlyData() throws Exception {
        StatistikService.Bulanan bulanan = new StatistikService.Bulanan(
                List.of("Jan 24", "Feb 24", "Mar 24"),
                List.of(new BigDecimal("10000000"), new BigDecimal("12000000"), new BigDecimal("11000000")),
                List.of(new BigDecimal("6000000"), new BigDecimal("7000000"), new BigDecimal("5000000"))
        );
        when(statistikService.bulanan(3)).thenReturn(bulanan);

        mockMvc.perform(get("/api/v1/stats/bulanan")
                        .param("jumlahBulan", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.labels").isArray())
                .andExpect(jsonPath("$.labels[0]").value("Jan 24"))
                .andExpect(jsonPath("$.pemasukan[0]").value(10000000));
    }
}