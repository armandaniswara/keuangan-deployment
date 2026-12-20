package com.example.Keuangan.controller;

import com.example.Keuangan.security.CurrentUser;
import com.example.Keuangan.service.ExchangeRateService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/tabungan")
@RequiredArgsConstructor
public class TabunganController {
    private final JdbcTemplate db;
    private final CurrentUser current;
    private final ExchangeRateService rates;

    public enum Lingkup { PRIBADI, KITA }

    public record TargetRequest(
            @NotNull Lingkup lingkup,
            @NotBlank @Size(max = 120) String nama,
            @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal targetDasarIdr,
            Boolean kunciSaldo,
            Boolean pakaiKursUsd,
            BigDecimal kursAcuanUsd
    ) {}

    public record AmountRequest(
            @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal jumlah
    ) {}

    public record ManualRateRequest(
            @NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal nilai
    ) {}

    public record TargetItem(
            long id,
            String lingkup,
            String nama,
            BigDecimal targetDasarIdr,
            BigDecimal targetDisesuaikanIdr,
            BigDecimal terkumpulIdr,
            BigDecimal terkumpulDisesuaikanIdr,
            boolean kunciSaldo,
            boolean pakaiKursUsd,
            BigDecimal kursAcuanUsd,
            BigDecimal deltaPersen,
            boolean aktif
    ) {}

    public record SummaryResponse(
            ExchangeRateService.RateInfo kurs,
            BigDecimal totalSaldo,
            BigDecimal savedLocked,
            BigDecimal availableSaldo,
            List<TargetItem> items
    ) {}

    private long requireAccess(Lingkup lingkup) {
        var user = current.getUser();
        if (lingkup == Lingkup.KITA) {
            Long pasangan = db.queryForObject("select pasangan from kita where id=1", Long.class);
            if (!user.getUsername().equalsIgnoreCase("admin") && !user.getId().equals(pasangan)) {
                throw new IllegalArgumentException("Akses khusus untuk pasangan");
            }
        }
        return user.getId();
    }

    private void requireTargetAccess(long targetId) {
        var rows = db.query(
                "select user_id, lingkup from target_tabungan where id=?",
                (r, n) -> new Object[]{r.getLong("user_id"), Lingkup.valueOf(r.getString("lingkup"))},
                targetId
        );
        if (rows.isEmpty()) throw new IllegalArgumentException("Target tabungan tidak ditemukan");
        long ownerId = (long) rows.getFirst()[0];
        Lingkup lingkup = (Lingkup) rows.getFirst()[1];
        long me = requireAccess(lingkup);
        if (lingkup == Lingkup.PRIBADI && ownerId != me) {
            throw new IllegalArgumentException("Target tabungan tidak ditemukan");
        }
    }

    private BigDecimal computeWalletBalance(long userId, Lingkup lingkup) {
        BigDecimal balance;
        if (lingkup == Lingkup.KITA) {
            balance = db.queryForObject("""
                select coalesce(sum(case when jenis='MASUK' then jumlah when jenis='KELUAR' then -jumlah else 0 end), 0)
                from cerita
                """, BigDecimal.class);
        } else {
            balance = db.queryForObject("""
                select coalesce(sum(case when jenis='PEMASUKAN' then jumlah when jenis='PENGELUARAN' then -jumlah else 0 end), 0)
                from transaksi where user_id=?
                """, BigDecimal.class, userId);
        }
        return balance == null ? BigDecimal.ZERO : balance;
    }

    @GetMapping
    public SummaryResponse list(@RequestParam(defaultValue = "PRIBADI") Lingkup lingkup) {
        long me = requireAccess(lingkup);
        var rate = rates.getUsdIdrRate();
        String sql = lingkup == Lingkup.KITA
                ? "select * from target_tabungan where lingkup='KITA' and aktif=true order by id desc"
                : "select * from target_tabungan where lingkup='PRIBADI' and user_id=? and aktif=true order by id desc";

        List<TargetItem> items = lingkup == Lingkup.KITA
                ? db.query(sql, (r, n) -> mapItem(r, rate.nilai()))
                : db.query(sql, (r, n) -> mapItem(r, rate.nilai()), me);

        BigDecimal savedLocked = items.stream()
                .filter(TargetItem::kunciSaldo)
                .map(TargetItem::terkumpulDisesuaikanIdr)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalSaldo = computeWalletBalance(me, lingkup);
        BigDecimal availableSaldo = totalSaldo.subtract(savedLocked);
        return new SummaryResponse(rate, totalSaldo, savedLocked, availableSaldo, items);
    }

    private TargetItem mapItem(java.sql.ResultSet r, BigDecimal currentRate) throws java.sql.SQLException {
        BigDecimal targetDasar = r.getBigDecimal("target_dasar_idr");
        BigDecimal terkumpul = r.getBigDecimal("terkumpul_idr");
        boolean pakaiKurs = r.getBoolean("pakai_kurs_usd");
        BigDecimal kursAcuan = r.getBigDecimal("kurs_acuan_usd");
        BigDecimal adjustedTarget = ExchangeRateService.calculateAdjustedTarget(targetDasar, pakaiKurs, kursAcuan, currentRate);
        BigDecimal adjustedSaved = ExchangeRateService.calculateAdjustedTarget(terkumpul, pakaiKurs, kursAcuan, currentRate);
        BigDecimal delta = pakaiKurs ? ExchangeRateService.calculateDeltaPercent(kursAcuan, currentRate) : BigDecimal.ZERO;
        return new TargetItem(
                r.getLong("id"),
                r.getString("lingkup"),
                r.getString("nama"),
                targetDasar,
                adjustedTarget,
                terkumpul,
                adjustedSaved,
                r.getBoolean("kunci_saldo"),
                pakaiKurs,
                kursAcuan,
                delta,
                r.getBoolean("aktif")
        );
    }

    @PostMapping
    @Transactional
    public void create(@Valid @RequestBody TargetRequest req) {
        long me = requireAccess(req.lingkup());
        boolean kunci = req.kunciSaldo() == null || req.kunciSaldo();
        boolean pakaiUsd = Boolean.TRUE.equals(req.pakaiKursUsd());
        BigDecimal acuan = pakaiUsd
                ? (req.kursAcuanUsd() != null && req.kursAcuanUsd().signum() > 0 ? req.kursAcuanUsd() : rates.getUsdIdrRate().nilai())
                : null;
        db.update("""
            insert into target_tabungan(user_id, lingkup, nama, target_dasar_idr, terkumpul_idr, kunci_saldo, pakai_kurs_usd, kurs_acuan_usd, aktif)
            values(?,?,?,?,0,?,?,?,true)
            """, me, req.lingkup().name(), req.nama().trim(), req.targetDasarIdr(), kunci, pakaiUsd, acuan);
    }

    @PutMapping("/{id}")
    @Transactional
    public void update(@PathVariable long id, @Valid @RequestBody TargetRequest req) {
        requireTargetAccess(id);
        boolean kunci = req.kunciSaldo() == null || req.kunciSaldo();
        boolean pakaiUsd = Boolean.TRUE.equals(req.pakaiKursUsd());
        BigDecimal existingAcuan = db.queryForObject("select kurs_acuan_usd from target_tabungan where id=?", BigDecimal.class, id);
        BigDecimal acuan = pakaiUsd
                ? (req.kursAcuanUsd() != null && req.kursAcuanUsd().signum() > 0
                    ? req.kursAcuanUsd()
                    : (existingAcuan != null ? existingAcuan : rates.getUsdIdrRate().nilai()))
                : null;
        db.update("""
            update target_tabungan set nama=?, target_dasar_idr=?, kunci_saldo=?, pakai_kurs_usd=?, kurs_acuan_usd=?
            where id=?
            """, req.nama().trim(), req.targetDasarIdr(), kunci, pakaiUsd, acuan, id);
    }

    @PostMapping("/{id}/sisihkan")
    @Transactional
    public void sisihkan(@PathVariable long id, @Valid @RequestBody AmountRequest req) {
        requireTargetAccess(id);
        db.update("update target_tabungan set terkumpul_idr = terkumpul_idr + ? where id=?", req.jumlah(), id);
    }

    @PostMapping("/{id}/tarik")
    @Transactional
    public void tarik(@PathVariable long id, @Valid @RequestBody AmountRequest req) {
        requireTargetAccess(id);
        BigDecimal currentSaved = db.queryForObject("select terkumpul_idr from target_tabungan where id=?", BigDecimal.class, id);
        if (currentSaved == null || currentSaved.compareTo(req.jumlah()) < 0) {
            throw new IllegalArgumentException("Dana tersimpan tidak mencukupi untuk ditarik");
        }
        db.update("update target_tabungan set terkumpul_idr = terkumpul_idr - ? where id=?", req.jumlah(), id);
    }

    @PostMapping("/{id}/reset-kurs")
    @Transactional
    public void resetKurs(@PathVariable long id) {
        requireTargetAccess(id);
        var currentRate = rates.getUsdIdrRate().nilai();
        db.update("update target_tabungan set pakai_kurs_usd=true, kurs_acuan_usd=? where id=?", currentRate, id);
    }

    @DeleteMapping("/{id}")
    @Transactional
    public void delete(@PathVariable long id) {
        requireTargetAccess(id);
        db.update("delete from target_tabungan where id=?", id);
    }

    @PutMapping("/kurs-manual")
    @Transactional
    public ExchangeRateService.RateInfo setManualRate(@Valid @RequestBody ManualRateRequest req) {
        current.getUser();
        return rates.setManualUsdIdrRate(req.nilai());
    }
}
