package com.example.Keuangan.controller;

import com.example.Keuangan.dto.KategoriTotal;
import com.example.Keuangan.entity.JenisTransaksi;
import com.example.Keuangan.entity.Transaksi;
import com.example.Keuangan.security.CurrentUser;
import com.example.Keuangan.service.StatistikService;
import com.example.Keuangan.service.TransaksiService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/transaksi")
@RequiredArgsConstructor
public class TransaksiController {

    private final TransaksiService transaksiService;
    private final StatistikService statistikService;
    private final CurrentUser currentUser;

    @GetMapping
    public ResponseEntity<Page<Transaksi>> getAll(
            @PageableDefault(size = 20, sort = "tanggal") Pageable pageable) {
        return ResponseEntity.ok(transaksiService.getAllTransaksi(pageable));
    }

    @GetMapping("/debug")
    public ResponseEntity<Map<String, Object>> debug() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean hasAuth = auth != null && auth.isAuthenticated();
        Object principal = hasAuth ? auth.getPrincipal() : null;
        String principalType = principal != null ? principal.getClass().getName() : "null";
        String username = hasAuth ? auth.getName() : "null";

        com.example.Keuangan.entity.User user = currentUser.getUser();
        Long userId = currentUser.getUserId();
        boolean isAuth = currentUser.isAuthenticated();

        Map<String, Object> serviceDebug = transaksiService.debugCurrentUser();

        return ResponseEntity.ok(Map.of(
                "controllerHasAuth", hasAuth,
                "controllerPrincipalType", principalType,
                "controllerUsername", username,
                "controllerCurrentUserUser", user != null ? user.getUsername() : "null",
                "controllerCurrentUserId", userId,
                "controllerCurrentUserIsAuth", isAuth,
                "serviceCurrentUserId", serviceDebug.get("serviceCurrentUserId"),
                "serviceCurrentUserUser", serviceDebug.get("serviceCurrentUserUser"),
                "serviceCurrentUserIdVal", serviceDebug.get("serviceCurrentUserIdVal"),
                "serviceCurrentUserIsAuth", serviceDebug.get("serviceCurrentUserIsAuth")
        ));
    }

    @GetMapping("/terbaru")
    public ResponseEntity<List<Transaksi>> getTerbaru() {
        return ResponseEntity.ok(transaksiService.getTerbaru());
    }

    @GetMapping("/{id}")
    public ResponseEntity<Transaksi> getById(@PathVariable Long id) {
        return ResponseEntity.ok(transaksiService.getTransaksiById(id));
    }

    public record TransaksiRequest(@NotNull LocalDate tanggal, @NotNull JenisTransaksi jenis,
                                    String kategori, Long kategoriId, String deskripsi,
                                    @NotNull @Positive BigDecimal jumlah) {
        Transaksi toEntity() {
            return Transaksi.builder().tanggal(tanggal).jenis(jenis).kategori(kategori)
                    .kategoriId(kategoriId).deskripsi(deskripsi).jumlah(jumlah).build();
        }
    }

    @PostMapping
    public ResponseEntity<Transaksi> create(@Valid @RequestBody TransaksiRequest request) {
        Transaksi saved = transaksiService.createTransaksi(request.toEntity());
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Transaksi> update(@PathVariable Long id, @Valid @RequestBody TransaksiRequest request) {
        Transaksi updated = transaksiService.updateTransaksi(id, request.toEntity());
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        transaksiService.deleteTransaksi(id);
        return ResponseEntity.noContent().build();
    }

    // Statistik endpoints
    @GetMapping("/statistik/total")
    public ResponseEntity<StatistikTotalResponse> getTotal(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dari,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate sampai) {

        BigDecimal pemasukan = transaksiService.getTotalPemasukan(dari, sampai);
        BigDecimal pengeluaran = transaksiService.getTotalPengeluaran(dari, sampai);

        if (pemasukan == null) pemasukan = BigDecimal.ZERO;
        if (pengeluaran == null) pengeluaran = BigDecimal.ZERO;

        return ResponseEntity.ok(new StatistikTotalResponse(pemasukan, pengeluaran, pemasukan.subtract(pengeluaran)));
    }

    @GetMapping("/statistik/total/semua")
    public ResponseEntity<StatistikTotalResponse> getTotalSemua() {
        BigDecimal pemasukan = transaksiService.getTotalPemasukanSemua();
        BigDecimal pengeluaran = transaksiService.getTotalPengeluaranSemua();

        if (pemasukan == null) pemasukan = BigDecimal.ZERO;
        if (pengeluaran == null) pengeluaran = BigDecimal.ZERO;

        return ResponseEntity.ok(new StatistikTotalResponse(pemasukan, pengeluaran, pemasukan.subtract(pengeluaran)));
    }

    @GetMapping("/statistik/kategori/pemasukan")
    public ResponseEntity<List<KategoriTotal>> getKategoriPemasukan(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dari,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate sampai) {
        return ResponseEntity.ok(transaksiService.getTotalPerKategoriPemasukan(dari, sampai));
    }

    @GetMapping("/statistik/kategori/pengeluaran")
    public ResponseEntity<List<KategoriTotal>> getKategoriPengeluaran(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dari,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate sampai) {
        return ResponseEntity.ok(transaksiService.getTotalPerKategoriPengeluaran(dari, sampai));
    }

    @GetMapping("/statistik/bulanan")
    public ResponseEntity<BulananResponse> getBulanan(@RequestParam(defaultValue = "6") int jumlah) {
        StatistikService.Bulanan data = statistikService.bulanan(jumlah);
        return ResponseEntity.ok(new BulananResponse(
            data.labels(),
            data.pemasukan().stream().map(BigDecimal::doubleValue).toList(),
            data.pengeluaran().stream().map(BigDecimal::doubleValue).toList()
        ));
    }

    // Response DTO untuk statistik total
    public record StatistikTotalResponse(
            BigDecimal totalPemasukan,
            BigDecimal totalPengeluaran,
            BigDecimal saldo
    ) {}

    // Response DTO untuk statistik bulanan
    public record BulananResponse(
            List<String> labels,
            List<Double> pemasukan,
            List<Double> pengeluaran
    ) {}
}