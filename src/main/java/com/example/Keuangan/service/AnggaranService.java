package com.example.Keuangan.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AnggaranService {
    private final JdbcTemplate db;

    public enum Lingkup { PRIBADI, KITA }
    public enum Peran { TABUNGAN, KEBUTUHAN, KEINGINAN, LAINNYA }
    public enum Mode { PERSEN, TETAP }
    public enum StatusAnggaran { AMAN, WASPADA, KRITIS }

    public record RuleItem(
            long id,
            String lingkup,
            String namaKantong,
            Peran peran,
            Mode mode,
            BigDecimal nilai,
            Long targetTabunganId,
            boolean aktif
    ) {}

    public record RuleInput(
            String namaKantong,
            Peran peran,
            Mode mode,
            BigDecimal nilai,
            Long targetTabunganId,
            Boolean aktif
    ) {}

    public record SplitAllocation(
            String namaKantong,
            Peran peran,
            Mode mode,
            BigDecimal nilaiAturan,
            BigDecimal nominalIdr
    ) {}

    public record AmbangConfig(
            int waspadaPct,
            int kritisPct,
            BigDecimal plafonManualIdr
    ) {}

    public record BudgetSummary(
            String lingkup,
            String bulan,
            int waspadaPct,
            int kritisPct,
            BigDecimal plafonManualIdr,
            BigDecimal totalPemasukanBulanIni,
            BigDecimal totalPengeluaranBulanIni,
            BigDecimal totalPlafonIdr,
            BigDecimal pemakaianPct,
            StatusAnggaran status,
            String warna,
            List<RuleItem> rules
    ) {}

    public static void validateThresholds(int waspadaPct, int kritisPct) {
        if (waspadaPct < 1 || kritisPct > 100 || waspadaPct >= kritisPct) {
            throw new IllegalArgumentException("Ambang batas harus memenuhi 1 <= waspada < kritis <= 100");
        }
    }

    public static StatusAnggaran evaluateStatus(BigDecimal pemakaianPct, int waspadaPct, int kritisPct) {
        validateThresholds(waspadaPct, kritisPct);
        if (pemakaianPct == null || pemakaianPct.compareTo(BigDecimal.valueOf(waspadaPct)) < 0) {
            return StatusAnggaran.AMAN;
        }
        if (pemakaianPct.compareTo(BigDecimal.valueOf(kritisPct)) < 0) {
            return StatusAnggaran.WASPADA;
        }
        return StatusAnggaran.KRITIS;
    }

    public static String colorFor(StatusAnggaran status) {
        return switch (status) {
            case AMAN -> "GREEN";
            case WASPADA -> "AMBER";
            case KRITIS -> "RED";
        };
    }

    public static List<SplitAllocation> calculateSplit(BigDecimal jumlah, List<RuleItem> rules) {
        if (jumlah == null || jumlah.signum() <= 0) return List.of();
        BigDecimal remaining = jumlah;
        List<SplitAllocation> result = new ArrayList<>();
        for (RuleItem r : rules) {
            if (!r.aktif()) continue;
            BigDecimal nominal;
            if (r.mode() == Mode.PERSEN) {
                nominal = jumlah.multiply(r.nilai())
                        .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            } else {
                nominal = r.nilai().setScale(2, RoundingMode.HALF_UP);
            }
            if (nominal.compareTo(remaining) > 0) {
                nominal = remaining.max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            }
            remaining = remaining.subtract(nominal);
            result.add(new SplitAllocation(r.namaKantong(), r.peran(), r.mode(), r.nilai(), nominal));
        }
        return result;
    }

    private long scopeOwnerId(long userId, Lingkup lingkup) {
        if (lingkup == Lingkup.PRIBADI) return userId;
        var admins = db.queryForList("select id from users where lower(username)='admin' order by id", Long.class);
        return admins.isEmpty() ? userId : admins.getFirst();
    }

    @Transactional
    public void ensureDefaults(long userId, Lingkup lingkup) {
        long owner = scopeOwnerId(userId, lingkup);
        Integer ruleCount = db.queryForObject(
                "select count(*) from aturan_alokasi where user_id=? and lingkup=?",
                Integer.class, owner, lingkup.name());
        if (ruleCount == null || ruleCount == 0) {
            insertRule(owner, lingkup, "Kebutuhan", Peran.KEBUTUHAN, Mode.PERSEN, BigDecimal.valueOf(50), null, true);
            insertRule(owner, lingkup, "Keinginan", Peran.KEINGINAN, Mode.PERSEN, BigDecimal.valueOf(30), null, true);
            insertRule(owner, lingkup, "Tabungan", Peran.TABUNGAN, Mode.PERSEN, BigDecimal.valueOf(20), null, true);
        }
        Integer ambangCount = db.queryForObject(
                "select count(*) from pengaturan_ambang where user_id=? and lingkup=?",
                Integer.class, owner, lingkup.name());
        if (ambangCount == null || ambangCount == 0) {
            db.update("""
                insert into pengaturan_ambang(user_id, lingkup, waspada_pct, kritis_pct, plafon_manual_idr, plafon_auto_idr, bulan_plafon)
                values(?, ?, 70, 90, null, 0, null)
                """, owner, lingkup.name());
        }
    }

    private void insertRule(long owner, Lingkup lingkup, String nama, Peran peran, Mode mode,
                            BigDecimal nilai, Long targetId, boolean aktif) {
        db.update("""
            insert into aturan_alokasi(user_id, lingkup, nama_kantong, peran, mode, nilai, target_tabungan_id, aktif)
            values(?,?,?,?,?,?,?,?)
            """, owner, lingkup.name(), nama.trim(), peran.name(), mode.name(), nilai, targetId, aktif);
    }

    public List<RuleItem> getRules(long userId, Lingkup lingkup) {
        long owner = scopeOwnerId(userId, lingkup);
        return db.query("""
            select id, lingkup, nama_kantong, peran, mode, nilai, target_tabungan_id, aktif
            from aturan_alokasi where user_id=? and lingkup=? order by id
            """, (r, n) -> new RuleItem(
                r.getLong("id"),
                r.getString("lingkup"),
                r.getString("nama_kantong"),
                Peran.valueOf(r.getString("peran")),
                Mode.valueOf(r.getString("mode")),
                r.getBigDecimal("nilai"),
                r.getObject("target_tabungan_id", Long.class),
                r.getBoolean("aktif")
        ), owner, lingkup.name());
    }

    @Transactional
    public List<RuleItem> saveRules(long userId, Lingkup lingkup, List<RuleInput> inputs) {
        if (inputs == null || inputs.isEmpty()) {
            throw new IllegalArgumentException("Minimal satu kantong alokasi harus diisi");
        }
        BigDecimal totalPct = BigDecimal.ZERO;
        for (RuleInput in : inputs) {
            if (in.namaKantong() == null || in.namaKantong().isBlank()) {
                throw new IllegalArgumentException("Nama kantong wajib diisi");
            }
            if (in.nilai() == null || in.nilai().signum() < 0) {
                throw new IllegalArgumentException("Nilai alokasi tidak boleh negatif");
            }
            boolean active = in.aktif() == null || in.aktif();
            if (active && in.mode() == Mode.PERSEN) {
                totalPct = totalPct.add(in.nilai());
            }
        }
        if (totalPct.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new IllegalArgumentException("Total alokasi persentase aktif tidak boleh melebihi 100%");
        }
        ensureDefaults(userId, lingkup);
        long owner = scopeOwnerId(userId, lingkup);
        db.update("delete from aturan_alokasi where user_id=? and lingkup=?", owner, lingkup.name());
        for (RuleInput in : inputs) {
            insertRule(owner, lingkup, in.namaKantong(), in.peran(), in.mode(),
                    in.nilai(), in.targetTabunganId(), in.aktif() == null || in.aktif());
        }
        return getRules(userId, lingkup);
    }

    @Transactional
    public void updateThresholds(long userId, Lingkup lingkup, int waspadaPct, int kritisPct, BigDecimal plafonManualIdr) {
        validateThresholds(waspadaPct, kritisPct);
        if (plafonManualIdr != null && plafonManualIdr.signum() < 0) {
            throw new IllegalArgumentException("Plafon manual tidak boleh negatif");
        }
        ensureDefaults(userId, lingkup);
        long owner = scopeOwnerId(userId, lingkup);
        BigDecimal manual = (plafonManualIdr != null && plafonManualIdr.signum() > 0) ? plafonManualIdr : null;
        db.update("""
            update pengaturan_ambang set waspada_pct=?, kritis_pct=?, plafon_manual_idr=?
            where user_id=? and lingkup=?
            """, waspadaPct, kritisPct, manual, owner, lingkup.name());
    }

    @Transactional
    public List<SplitAllocation> applyAutoSplit(long userId, Lingkup lingkup, BigDecimal jumlahPemasukan, LocalDate tanggal) {
        if (jumlahPemasukan == null || jumlahPemasukan.signum() <= 0) return List.of();
        ensureDefaults(userId, lingkup);
        long owner = scopeOwnerId(userId, lingkup);
        List<RuleItem> rules = getRules(userId, lingkup);
        List<SplitAllocation> splits = calculateSplit(jumlahPemasukan, rules);

        String ym = YearMonth.from(tanggal != null ? tanggal : LocalDate.now(ZoneId.of("Asia/Jakarta"))).toString();
        BigDecimal budgetAddition = BigDecimal.ZERO;

        for (int i = 0; i < splits.size(); i++) {
            SplitAllocation alloc = splits.get(i);
            if (alloc.nominalIdr().signum() <= 0) continue;
            if (alloc.peran() == Peran.TABUNGAN) {
                RuleItem matchingRule = rules.stream()
                        .filter(r -> r.aktif() && r.peran() == Peran.TABUNGAN && r.namaKantong().equals(alloc.namaKantong()))
                        .findFirst().orElse(null);
                creditSavingsTarget(owner, lingkup, alloc.nominalIdr(), matchingRule != null ? matchingRule.targetTabunganId() : null);
            } else {
                budgetAddition = budgetAddition.add(alloc.nominalIdr());
            }
        }

        if (budgetAddition.signum() > 0) {
            String existingMonth = db.queryForObject(
                    "select bulan_plafon from pengaturan_ambang where user_id=? and lingkup=?",
                    String.class, owner, lingkup.name());
            if (ym.equals(existingMonth)) {
                db.update("""
                    update pengaturan_ambang set plafon_auto_idr = plafon_auto_idr + ?
                    where user_id=? and lingkup=?
                    """, budgetAddition, owner, lingkup.name());
            } else {
                db.update("""
                    update pengaturan_ambang set plafon_auto_idr = ?, bulan_plafon = ?
                    where user_id=? and lingkup=?
                    """, budgetAddition, ym, owner, lingkup.name());
            }
        }
        return splits;
    }

    private void creditSavingsTarget(long owner, Lingkup lingkup, BigDecimal amount, Long preferredTargetId) {
        if (preferredTargetId != null) {
            int updated = db.update(
                    "update target_tabungan set terkumpul_idr = terkumpul_idr + ? where id=? and aktif=true",
                    amount, preferredTargetId);
            if (updated > 0) return;
        }
        String findSql = lingkup == Lingkup.KITA
                ? "select id from target_tabungan where lingkup='KITA' and aktif=true order by id limit 1"
                : "select id from target_tabungan where lingkup='PRIBADI' and user_id=? and aktif=true order by id limit 1";
        List<Long> ids = lingkup == Lingkup.KITA
                ? db.queryForList(findSql, Long.class)
                : db.queryForList(findSql, Long.class, owner);
        if (!ids.isEmpty()) {
            db.update("update target_tabungan set terkumpul_idr = terkumpul_idr + ? where id=?", amount, ids.getFirst());
        } else {
            BigDecimal defaultGoal = amount.multiply(BigDecimal.valueOf(12)).max(BigDecimal.valueOf(1000000));
            db.update("""
                insert into target_tabungan(user_id, lingkup, nama, target_dasar_idr, terkumpul_idr, kunci_saldo, pakai_kurs_usd, aktif)
                values(?,?,?,?,?,true,false,true)
                """, owner, lingkup.name(), "Tabungan Otomatis", defaultGoal, amount);
        }
    }

    @Transactional
    public BudgetSummary getSummary(long userId, Lingkup lingkup, String bulanParam) {
        ensureDefaults(userId, lingkup);
        long owner = scopeOwnerId(userId, lingkup);
        YearMonth ym = (bulanParam != null && bulanParam.matches("\\d{4}-\\d{2}"))
                ? YearMonth.parse(bulanParam)
                : YearMonth.now(ZoneId.of("Asia/Jakarta"));
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.atEndOfMonth();

        List<RuleItem> rules = getRules(userId, lingkup);
        var ambangRow = db.queryForMap(
                "select waspada_pct, kritis_pct, plafon_manual_idr, plafon_auto_idr, bulan_plafon from pengaturan_ambang where user_id=? and lingkup=?",
                owner, lingkup.name());
        int waspada = ((Number) ambangRow.get("waspada_pct")).intValue();
        int kritis = ((Number) ambangRow.get("kritis_pct")).intValue();
        BigDecimal plafonManual = (BigDecimal) ambangRow.get("plafon_manual_idr");
        BigDecimal plafonAuto = (BigDecimal) ambangRow.get("plafon_auto_idr");
        String bulanPlafon = (String) ambangRow.get("bulan_plafon");

        BigDecimal pemasukan;
        BigDecimal pengeluaran;
        if (lingkup == Lingkup.KITA) {
            pemasukan = db.queryForObject(
                    "select coalesce(sum(jumlah),0) from cerita where jenis='MASUK' and tanggal between ? and ?",
                    BigDecimal.class, start, end);
            pengeluaran = db.queryForObject(
                    "select coalesce(sum(jumlah),0) from cerita where jenis='KELUAR' and tanggal between ? and ?",
                    BigDecimal.class, start, end);
        } else {
            pemasukan = db.queryForObject(
                    "select coalesce(sum(jumlah),0) from transaksi where user_id=? and jenis='PEMASUKAN' and tanggal between ? and ?",
                    BigDecimal.class, userId, start, end);
            pengeluaran = db.queryForObject(
                    "select coalesce(sum(jumlah),0) from transaksi where user_id=? and jenis='PENGELUARAN' and tanggal between ? and ?",
                    BigDecimal.class, userId, start, end);
        }
        if (pemasukan == null) pemasukan = BigDecimal.ZERO;
        if (pengeluaran == null) pengeluaran = BigDecimal.ZERO;

        BigDecimal totalPlafon;
        if (plafonManual != null && plafonManual.signum() > 0) {
            totalPlafon = plafonManual;
        } else if (ym.toString().equals(bulanPlafon) && plafonAuto != null && plafonAuto.signum() > 0) {
            totalPlafon = plafonAuto;
        } else {
            totalPlafon = calculateSplit(pemasukan, rules).stream()
                    .filter(s -> s.peran() != Peran.TABUNGAN)
                    .map(SplitAllocation::nominalIdr)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        BigDecimal pct = totalPlafon.signum() > 0
                ? pengeluaran.multiply(BigDecimal.valueOf(100)).divide(totalPlafon, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        StatusAnggaran status = evaluateStatus(pct, waspada, kritis);
        return new BudgetSummary(
                lingkup.name(),
                ym.toString(),
                waspada,
                kritis,
                plafonManual,
                pemasukan,
                pengeluaran,
                totalPlafon,
                pct,
                status,
                colorFor(status),
                rules
        );
    }
}
