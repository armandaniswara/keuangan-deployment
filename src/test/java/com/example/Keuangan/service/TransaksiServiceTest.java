package com.example.Keuangan.service;

import com.example.Keuangan.dto.KategoriTotal;
import com.example.Keuangan.entity.JenisTransaksi;
import com.example.Keuangan.entity.Kategori;
import com.example.Keuangan.entity.Transaksi;
import com.example.Keuangan.entity.User;
import com.example.Keuangan.repository.TransaksiRepository;
import com.example.Keuangan.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransaksiServiceTest {

    @Mock
    TransaksiRepository transaksiRepository;

    @Mock
    CurrentUser currentUser;

    @Mock
    KategoriService kategoriService;

    @InjectMocks
    TransaksiService transaksiService;

    private User testUser;
    private Transaksi testTransaksi;

    @BeforeEach
    void setUp() {
        testUser = new User();
        testUser.setId(1L);
        testUser.setUsername("testuser");

        testTransaksi = new Transaksi();
        testTransaksi.setId(1L);
        testTransaksi.setUser(testUser);
        testTransaksi.setTanggal(LocalDate.now());
        testTransaksi.setJenis(JenisTransaksi.PEMASUKAN);
        testTransaksi.setKategori("Gaji");
        testTransaksi.setDeskripsi("Gaji bulanan");
        testTransaksi.setJumlah(new BigDecimal("5000000"));
    }

    @Test
    void getAllTransaksi_shouldReturnPagedTransactions() {
        Page<Transaksi> page = new PageImpl<>(List.of(testTransaksi));
        when(currentUser.getUserId()).thenReturn(1L);
        when(transaksiRepository.findByUserIdOrderByTanggalDescIdDesc(eq(1L), any()))
                .thenReturn(page);

        Page<Transaksi> result = transaksiService.getAllTransaksi(PageRequest.of(0, 10));

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).getId()).isEqualTo(1L);
    }

    @Test
    void getTerbaru_shouldReturnTop10Transactions() {
        when(currentUser.getUserId()).thenReturn(1L);
        when(transaksiRepository.findTop10ByUserIdOrderByTanggalDescIdDesc(1L))
                .thenReturn(List.of(testTransaksi));

        List<Transaksi> result = transaksiService.getTerbaru();

        assertThat(result).hasSize(1);
        verify(transaksiRepository).findTop10ByUserIdOrderByTanggalDescIdDesc(1L);
    }

    @Test
    void getTransaksiById_shouldReturnTransactionWhenFound() {
        when(currentUser.getUserId()).thenReturn(1L);
        when(transaksiRepository.findByIdAndUserId(1L, 1L)).thenReturn(testTransaksi);

        Transaksi result = transaksiService.getTransaksiById(1L);

        assertThat(result).isEqualTo(testTransaksi);
    }

    @Test
    void getTransaksiById_shouldThrowExceptionWhenNotFound() {
        when(currentUser.getUserId()).thenReturn(1L);
        when(transaksiRepository.findByIdAndUserId(1L, 1L)).thenReturn(null);

        assertThatThrownBy(() -> transaksiService.getTransaksiById(1L))
                .isInstanceOf(TransaksiService.TransaksiNotFoundException.class)
                .hasMessageContaining("Transaksi not found: 1");
    }

    @Test
    void createTransaksi_shouldSetUserAndSave() {
        when(currentUser.getUser()).thenReturn(testUser);
        when(transaksiRepository.save(any(Transaksi.class))).thenAnswer(inv -> inv.getArgument(0));

        Transaksi input = new Transaksi();
        input.setTanggal(LocalDate.now());
        input.setJenis(JenisTransaksi.PENGELUARAN);
        input.setKategoriId(3L);
        Kategori food = mock(Kategori.class);
        when(food.getId()).thenReturn(3L);
        when(food.getNama()).thenReturn("Makanan & Minuman");
        when(kategoriService.resolve(3L, null, JenisTransaksi.PENGELUARAN, null)).thenReturn(food);
        input.setJumlah(new BigDecimal("50000"));

        Transaksi result = transaksiService.createTransaksi(input);

        assertThat(result.getUser()).isEqualTo(testUser);
        assertThat(result.getKategori()).isEqualTo("Makanan & Minuman");
        verify(transaksiRepository).save(input);
    }

    @Test
    void updateTransaksi_shouldUpdateFieldsAndSave() {
        Transaksi existing = new Transaksi();
        existing.setId(1L);
        existing.setUser(testUser);
        existing.setTanggal(LocalDate.now().minusDays(1));
        existing.setJenis(JenisTransaksi.PEMASUKAN);
        existing.setKategori("Lama");
        existing.setJumlah(new BigDecimal("1000000"));

        when(currentUser.getUserId()).thenReturn(1L);
        when(transaksiRepository.findByIdAndUserId(1L, 1L)).thenReturn(existing);
        when(transaksiRepository.save(any(Transaksi.class))).thenAnswer(inv -> inv.getArgument(0));

        Transaksi updateData = new Transaksi();
        updateData.setTanggal(LocalDate.now());
        updateData.setJenis(JenisTransaksi.PENGELUARAN);
        updateData.setKategori("Baru");
        Kategori category = mock(Kategori.class);
        when(category.getNama()).thenReturn("Baru");
        when(category.getId()).thenReturn(5L);
        when(kategoriService.resolve(null, "Baru", JenisTransaksi.PENGELUARAN, null)).thenReturn(category);
        updateData.setDeskripsi("Deskripsi baru");
        updateData.setJumlah(new BigDecimal("2000000"));

        Transaksi result = transaksiService.updateTransaksi(1L, updateData);

        assertThat(result.getTanggal()).isEqualTo(LocalDate.now());
        assertThat(result.getJenis()).isEqualTo(JenisTransaksi.PENGELUARAN);
        assertThat(result.getKategori()).isEqualTo("Baru");
        assertThat(result.getDeskripsi()).isEqualTo("Deskripsi baru");
        assertThat(result.getJumlah()).isEqualByComparingTo("2000000");
    }

    @Test
    void deleteTransaksi_shouldDeleteWhenFound() {
        when(currentUser.getUserId()).thenReturn(1L);
        when(transaksiRepository.findByIdAndUserId(1L, 1L)).thenReturn(testTransaksi);

        transaksiService.deleteTransaksi(1L);

        verify(transaksiRepository).delete(testTransaksi);
    }

    @Test
    void getTotalPemasukan_shouldReturnSum() {
        when(currentUser.getUserId()).thenReturn(1L);
        when(transaksiRepository.totalByJenisAndUserId(eq(1L), eq(JenisTransaksi.PEMASUKAN), any(), any()))
                .thenReturn(new BigDecimal("10000000"));

        BigDecimal result = transaksiService.getTotalPemasukan(LocalDate.now().minusDays(30), LocalDate.now());

        assertThat(result).isEqualByComparingTo("10000000");
    }

    @Test
    void getTotalPengeluaran_shouldReturnSum() {
        when(currentUser.getUserId()).thenReturn(1L);
        when(transaksiRepository.totalByJenisAndUserId(eq(1L), eq(JenisTransaksi.PENGELUARAN), any(), any()))
                .thenReturn(new BigDecimal("5000000"));

        BigDecimal result = transaksiService.getTotalPengeluaran(LocalDate.now().minusDays(30), LocalDate.now());

        assertThat(result).isEqualByComparingTo("5000000");
    }

    @Test
    void getTotalPemasukanSemua_shouldReturnSum() {
        when(currentUser.getUserId()).thenReturn(1L);
        when(transaksiRepository.totalByJenisSemuaAndUserId(1L, JenisTransaksi.PEMASUKAN))
                .thenReturn(new BigDecimal("50000000"));

        BigDecimal result = transaksiService.getTotalPemasukanSemua();

        assertThat(result).isEqualByComparingTo("50000000");
    }

    @Test
    void getTotalPerKategoriPemasukan_shouldReturnList() {
        when(currentUser.getUserId()).thenReturn(1L);
        when(transaksiRepository.totalPerKategoriByUserId(eq(1L), eq(JenisTransaksi.PEMASUKAN), any(), any()))
                .thenReturn(List.of(new KategoriTotal("Gaji", new BigDecimal("5000000"))));

        List<KategoriTotal> result = transaksiService.getTotalPerKategoriPemasukan(LocalDate.now().minusDays(30), LocalDate.now());

        assertThat(result).hasSize(1);
        assertThat(result.get(0).kategori()).isEqualTo("Gaji");
    }

    @Test
    void getCurrentUserId_shouldThrowExceptionWhenNotAuthenticated() {
        when(currentUser.getUserId()).thenReturn(null);

        assertThatThrownBy(() -> transaksiService.getAllTransaksi(PageRequest.of(0, 10)))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("User not authenticated");
    }
}
