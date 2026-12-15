package com.example.Keuangan.controller;

import com.example.Keuangan.dto.KategoriTotal;
import com.example.Keuangan.entity.JenisTransaksi;
import com.example.Keuangan.entity.Transaksi;
import com.example.Keuangan.security.CurrentUser;
import com.example.Keuangan.service.TransaksiService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = TransaksiController.class, excludeAutoConfiguration = {
        org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration.class,
        org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration.class,
        org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration.class,
        org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration.class
})
class TransaksiControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    TransaksiService transaksiService;

    @MockitoBean
    CurrentUser currentUser;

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

    @MockitoBean
    com.example.Keuangan.service.StatistikService statistikService;

    @Test
    @WithMockUser(username = "testuser")
    void getAll_shouldReturnPagedTransactions() throws Exception {
        Transaksi t = new Transaksi();
        t.setId(1L);
        t.setTanggal(LocalDate.now());
        t.setJenis(JenisTransaksi.PEMASUKAN);
        t.setKategori("Gaji");
        t.setJumlah(new BigDecimal("5000000"));

        Page<Transaksi> page = new PageImpl<>(List.of(t));
        when(transaksiService.getAllTransaksi(any())).thenReturn(page);

        mockMvc.perform(get("/api/v1/transaksi")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].kategori").value("Gaji"));
    }

    @Test
    @WithMockUser(username = "testuser")
    void getTerbaru_shouldReturnRecentTransactions() throws Exception {
        Transaksi t = new Transaksi();
        t.setId(1L);
        t.setKategori("Gaji");

        when(transaksiService.getTerbaru()).thenReturn(List.of(t));

        mockMvc.perform(get("/api/v1/transaksi/terbaru"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].kategori").value("Gaji"));
    }

    @Test
    @WithMockUser(username = "testuser")
    void getById_shouldReturnTransaction() throws Exception {
        Transaksi t = new Transaksi();
        t.setId(1L);
        t.setKategori("Gaji");
        t.setJumlah(new BigDecimal("5000000"));

        when(transaksiService.getTransaksiById(1L)).thenReturn(t);

        mockMvc.perform(get("/api/v1/transaksi/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.kategori").value("Gaji"));
    }

    @Test
    @WithMockUser(username = "testuser")
    void getById_shouldReturn404WhenNotFound() throws Exception {
        when(transaksiService.getTransaksiById(999L))
                .thenThrow(new TransaksiService.TransaksiNotFoundException("Not found"));

        mockMvc.perform(get("/api/v1/transaksi/999"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "testuser")
    void create_shouldReturnCreatedTransaction() throws Exception {
        Transaksi t = new Transaksi();
        t.setId(1L);
        t.setTanggal(LocalDate.now());
        t.setJenis(JenisTransaksi.PEMASUKAN);
        t.setKategori("Gaji");
        t.setJumlah(new BigDecimal("5000000"));

        when(transaksiService.createTransaksi(any(Transaksi.class))).thenReturn(t);

        mockMvc.perform(post("/api/v1/transaksi")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":999,"createdAt":"2026-01-01T00:00:00","user":{"id":999},"tanggal":"2024-01-15","jenis":"PEMASUKAN","kategori":"Gaji","deskripsi":"Gaji bulanan","jumlah":5000000}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.kategori").value("Gaji"));
        verify(transaksiService).createTransaksi(argThat(input -> input.getId() == null
                && input.getUser() == null && input.getCreatedAt() == null));
    }

    @Test
    @WithMockUser(username = "testuser")
    void update_shouldReturnUpdatedTransaction() throws Exception {
        Transaksi t = new Transaksi();
        t.setId(1L);
        t.setKategori("Updated");
        t.setJumlah(new BigDecimal("6000000"));

        when(transaksiService.updateTransaksi(eq(1L), any(Transaksi.class))).thenReturn(t);

        mockMvc.perform(put("/api/v1/transaksi/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tanggal":"2024-01-15","jenis":"PENGELUARAN","kategori":"Updated","deskripsi":"Updated","jumlah":6000000}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kategori").value("Updated"));
    }

    @Test
    @WithMockUser(username = "testuser")
    void delete_shouldReturnNoContent() throws Exception {
        doNothing().when(transaksiService).deleteTransaksi(1L);

        mockMvc.perform(delete("/api/v1/transaksi/1"))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(username = "testuser")
    void total_shouldReturnSummary() throws Exception {
        when(transaksiService.getTotalPemasukan(any(), any())).thenReturn(new BigDecimal("10000000"));
        when(transaksiService.getTotalPengeluaran(any(), any())).thenReturn(new BigDecimal("6000000"));

        mockMvc.perform(get("/api/v1/transaksi/statistik/total")
                        .param("dari", "2024-01-01")
                        .param("sampai", "2024-01-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPemasukan").value(10000000))
                .andExpect(jsonPath("$.totalPengeluaran").value(6000000))
                .andExpect(jsonPath("$.saldo").value(4000000));
    }

    @Test
    @WithMockUser(username = "testuser")
    void totalSemua_shouldReturnSummary() throws Exception {
        when(transaksiService.getTotalPemasukanSemua()).thenReturn(new BigDecimal("50000000"));
        when(transaksiService.getTotalPengeluaranSemua()).thenReturn(new BigDecimal("30000000"));

        mockMvc.perform(get("/api/v1/transaksi/statistik/total/semua"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPemasukan").value(50000000))
                .andExpect(jsonPath("$.totalPengeluaran").value(30000000))
                .andExpect(jsonPath("$.saldo").value(20000000));
    }

    @Test
    @WithMockUser(username = "testuser")
    void kategoriPemasukan_shouldReturnCategoryBreakdown() throws Exception {
        when(transaksiService.getTotalPerKategoriPemasukan(any(), any()))
                .thenReturn(List.of(new KategoriTotal("Gaji", new BigDecimal("5000000"))));

        mockMvc.perform(get("/api/v1/transaksi/statistik/kategori/pemasukan")
                        .param("dari", "2024-01-01")
                        .param("sampai", "2024-01-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].kategori").value("Gaji"))
                .andExpect(jsonPath("$[0].total").value(5000000));
    }

    @Test
    @WithMockUser(username = "testuser")
    void kategoriPengeluaran_shouldReturnCategoryBreakdown() throws Exception {
        when(transaksiService.getTotalPerKategoriPengeluaran(any(), any()))
                .thenReturn(List.of(new KategoriTotal("Makanan", new BigDecimal("3000000"))));

        mockMvc.perform(get("/api/v1/transaksi/statistik/kategori/pengeluaran")
                        .param("dari", "2024-01-01")
                        .param("sampai", "2024-01-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].kategori").value("Makanan"))
                .andExpect(jsonPath("$[0].total").value(3000000));
    }

    @Test
    @WithMockUser(username = "testuser")
    void bulanan_shouldReturnMonthlyData() throws Exception {
        com.example.Keuangan.service.StatistikService.Bulanan bulanan =
            new com.example.Keuangan.service.StatistikService.Bulanan(
                List.of("Jan 24", "Feb 24", "Mar 24"),
                List.of(new BigDecimal("10000000"), new BigDecimal("12000000"), new BigDecimal("11000000")),
                List.of(new BigDecimal("6000000"), new BigDecimal("7000000"), new BigDecimal("5000000"))
            );
        when(statistikService.bulanan(3)).thenReturn(bulanan);

        mockMvc.perform(get("/api/v1/transaksi/statistik/bulanan")
                        .param("jumlah", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.labels").isArray())
                .andExpect(jsonPath("$.pemasukan").isArray())
                .andExpect(jsonPath("$.pengeluaran").isArray());
    }
}