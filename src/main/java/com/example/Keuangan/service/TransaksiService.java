package com.example.Keuangan.service;

import com.example.Keuangan.dto.KategoriTotal;
import com.example.Keuangan.entity.JenisTransaksi;
import com.example.Keuangan.entity.Transaksi;
import com.example.Keuangan.entity.User;
import com.example.Keuangan.repository.TransaksiRepository;
import com.example.Keuangan.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TransaksiService {

    private final TransaksiRepository transaksiRepository;
    private final CurrentUser currentUser;
    private final KategoriService kategoriService;

    public Map<String, Object> debugCurrentUser() {
        com.example.Keuangan.entity.User user = currentUser.getUser();
        Long userId = currentUser.getUserId();
        boolean isAuth = currentUser.isAuthenticated();
        return Map.of(
                "serviceCurrentUserId", System.identityHashCode(currentUser),
                "serviceCurrentUserUser", user != null ? user.getUsername() : "null",
                "serviceCurrentUserIdVal", userId,
                "serviceCurrentUserIsAuth", isAuth
        );
    }

    private Long getCurrentUserId() {
        Long userId = currentUser.getUserId();
        if (userId == null) {
            throw new SecurityException("User not authenticated");
        }
        return userId;
    }

    public Page<Transaksi> getAllTransaksi(Pageable pageable) {
        return transaksiRepository.findByUserIdOrderByTanggalDescIdDesc(getCurrentUserId(), pageable);
    }

    public List<Transaksi> getTerbaru() {
        return transaksiRepository.findTop10ByUserIdOrderByTanggalDescIdDesc(getCurrentUserId());
    }

    public Transaksi getTransaksiById(Long id) {
        Transaksi transaksi = transaksiRepository.findByIdAndUserId(id, getCurrentUserId());
        if (transaksi == null) {
            throw new TransaksiNotFoundException("Transaksi not found: " + id);
        }
        return transaksi;
    }

    @Transactional
    public Transaksi createTransaksi(Transaksi transaksi) {
        transaksi.setId(null);
        applyKategori(transaksi, transaksi);
        User user = currentUser.getUser();
        transaksi.setUser(user);
        return transaksiRepository.save(transaksi);
    }

    @Transactional
    public Transaksi updateTransaksi(Long id, Transaksi updateData) {
        Transaksi existing = getTransaksiById(id);

        applyKategori(existing, updateData);
        existing.setTanggal(updateData.getTanggal());
        existing.setJenis(updateData.getJenis());
        existing.setDeskripsi(updateData.getDeskripsi());
        existing.setJumlah(updateData.getJumlah());

        return transaksiRepository.save(existing);
    }

    private void applyKategori(Transaksi target, Transaksi input) {
        var k = kategoriService.resolve(input.getKategoriId(), input.getKategori(), input.getJenis(),
                target.getId() == null ? null : target.getKategoriId());
        target.setKategoriId(k.getId());
        target.setKategori(k.getNama());
    }

    @Transactional
    public void deleteTransaksi(Long id) {
        Transaksi transaksi = getTransaksiById(id);
        transaksiRepository.delete(transaksi);
    }

    // Statistik
    public BigDecimal getTotalPemasukan(LocalDate dari, LocalDate sampai) {
        return transaksiRepository.totalByJenisAndUserId(getCurrentUserId(), JenisTransaksi.PEMASUKAN, dari, sampai);
    }

    public BigDecimal getTotalPengeluaran(LocalDate dari, LocalDate sampai) {
        return transaksiRepository.totalByJenisAndUserId(getCurrentUserId(), JenisTransaksi.PENGELUARAN, dari, sampai);
    }

    public BigDecimal getTotalPemasukanSemua() {
        return transaksiRepository.totalByJenisSemuaAndUserId(getCurrentUserId(), JenisTransaksi.PEMASUKAN);
    }

    public BigDecimal getTotalPengeluaranSemua() {
        return transaksiRepository.totalByJenisSemuaAndUserId(getCurrentUserId(), JenisTransaksi.PENGELUARAN);
    }

    public List<KategoriTotal> getTotalPerKategoriPemasukan(LocalDate dari, LocalDate sampai) {
        return transaksiRepository.totalPerKategoriByUserId(getCurrentUserId(), JenisTransaksi.PEMASUKAN, dari, sampai);
    }

    public List<KategoriTotal> getTotalPerKategoriPengeluaran(LocalDate dari, LocalDate sampai) {
        return transaksiRepository.totalPerKategoriByUserId(getCurrentUserId(), JenisTransaksi.PENGELUARAN, dari, sampai);
    }

    public static class TransaksiNotFoundException extends RuntimeException {
        public TransaksiNotFoundException(String message) {
            super(message);
        }
    }
}
