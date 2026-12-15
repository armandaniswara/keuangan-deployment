package com.example.Keuangan.service;

import com.example.Keuangan.dto.KategoriTotal;
import com.example.Keuangan.entity.JenisTransaksi;
import com.example.Keuangan.repository.TransaksiRepository;
import com.example.Keuangan.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StatistikServiceTest {

    @Mock
    TransaksiRepository repository;

    @Mock
    CurrentUser currentUser;

    @InjectMocks
    StatistikService statistikService;

    @BeforeEach
    void setUp() {
        when(currentUser.getUserId()).thenReturn(1L);
    }

    @Test
    void ringkasan_shouldReturnCalculatedSummary() {
        YearMonth bulan = YearMonth.of(2024, 1);

        when(repository.totalByJenisAndUserId(eq(1L), eq(JenisTransaksi.PEMASUKAN), any(), any()))
                .thenReturn(new BigDecimal("10000000"));
        when(repository.totalByJenisAndUserId(eq(1L), eq(JenisTransaksi.PENGELUARAN), any(), any()))
                .thenReturn(new BigDecimal("6000000"));
        when(repository.totalByJenisSemuaAndUserId(1L, JenisTransaksi.PEMASUKAN))
                .thenReturn(new BigDecimal("50000000"));
        when(repository.totalByJenisSemuaAndUserId(1L, JenisTransaksi.PENGELUARAN))
                .thenReturn(new BigDecimal("30000000"));

        StatistikService.Ringkasan result = statistikService.ringkasan(bulan);

        assertThat(result.pemasukan()).isEqualByComparingTo("10000000");
        assertThat(result.pengeluaran()).isEqualByComparingTo("6000000");
        assertThat(result.saldoBulananIni()).isEqualByComparingTo("4000000");
        assertThat(result.totalSaldo()).isEqualByComparingTo("20000000");
    }

    @Test
    void ringkasan_shouldHandleNullReturnsAsZero() {
        YearMonth bulan = YearMonth.of(2024, 1);

        when(repository.totalByJenisAndUserId(eq(1L), any(), any(), any())).thenReturn(null);
        when(repository.totalByJenisSemuaAndUserId(eq(1L), any())).thenReturn(null);

        StatistikService.Ringkasan result = statistikService.ringkasan(bulan);

        assertThat(result.pemasukan()).isEqualByComparingTo("0");
        assertThat(result.pengeluaran()).isEqualByComparingTo("0");
        assertThat(result.saldoBulananIni()).isEqualByComparingTo("0");
        assertThat(result.totalSaldo()).isEqualByComparingTo("0");
    }

    @Test
    void pengeluaranPerKategori_shouldReturnList() {
        YearMonth bulan = YearMonth.of(2024, 1);

        when(repository.totalPerKategoriByUserId(eq(1L), eq(JenisTransaksi.PENGELUARAN), any(), any()))
                .thenReturn(List.of(
                        new KategoriTotal("Makanan", new BigDecimal("3000000")),
                        new KategoriTotal("Transport", new BigDecimal("2000000"))
                ));

        List<KategoriTotal> result = statistikService.pengeluaranPerKategori(bulan);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).kategori()).isEqualTo("Makanan");
        assertThat(result.get(0).total()).isEqualByComparingTo("3000000");
    }

    @Test
    void bulanan_shouldReturnDataForLastNMonths() {
        when(repository.totalByJenisAndUserId(eq(1L), eq(JenisTransaksi.PEMASUKAN), any(), any()))
                .thenReturn(new BigDecimal("10000000"));
        when(repository.totalByJenisAndUserId(eq(1L), eq(JenisTransaksi.PENGELUARAN), any(), any()))
                .thenReturn(new BigDecimal("6000000"));

        StatistikService.Bulanan result = statistikService.bulanan(3);

        assertThat(result.labels()).hasSize(3);
        assertThat(result.pemasukan()).hasSize(3);
        assertThat(result.pengeluaran()).hasSize(3);
        assertThat(result.pemasukan().get(0)).isEqualByComparingTo("10000000");
    }

    @Test
    void getCurrentUserId_shouldThrowExceptionWhenNotAuthenticated() {
        when(currentUser.getUserId()).thenReturn(null);

        assertThatThrownBy(() -> statistikService.ringkasan(YearMonth.now()))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("User not authenticated");
    }
}