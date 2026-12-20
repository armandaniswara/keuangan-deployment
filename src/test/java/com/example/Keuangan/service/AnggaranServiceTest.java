package com.example.Keuangan.service;

import com.example.Keuangan.controller.AnggaranController;
import com.example.Keuangan.controller.AnggaranController.*;
import com.example.Keuangan.entity.User;
import com.example.Keuangan.repository.UserRepository;
import com.example.Keuangan.security.CurrentUser;
import com.example.Keuangan.service.AnggaranService.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.jdbc.Sql;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@DataJpaTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
@Sql(
        scripts = {
                "classpath:db/migration/V6__Kita.sql",
                "classpath:db/migration/V9__Savings_and_usd_rate.sql",
                "classpath:db/migration/V10__Auto_split_and_budget_alerts.sql"
        },
        executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS
)
class AnggaranServiceTest {
    @Autowired UserRepository users;
    @Autowired JdbcTemplate db;

    User user(String name) {
        return users.saveAndFlush(User.builder().username(name).email(name + "@gmail.com").password("!google-only").build());
    }

    @Test void default50_30_20PercentAutoSplitCreditsSavingsAndSetsMonthlyCeiling() {
        var admin = user("admin");
        var current = mock(CurrentUser.class);
        when(current.getUser()).thenReturn(admin);

        var service = new AnggaranService(db);
        var controller = new AnggaranController(service, current, db);
        LocalDate today = LocalDate.of(2026, 12, 19);

        // Create a savings target first so 20% auto-split credits it
        db.update("""
            insert into target_tabungan(user_id, lingkup, nama, target_dasar_idr, terkumpul_idr, kunci_saldo, pakai_kurs_usd, aktif)
            values(?,?,?,?,0,true,false,true)
            """, admin.getId(), "PRIBADI", "Dana Darurat", BigDecimal.valueOf(10000000));

        // Apply auto-split on Rp 10,000,000 income -> 5,000,000 Kebutuhan, 3,000,000 Keinginan, 2,000,000 Tabungan
        var splits = controller.apply(new ApplySplitRequest(Lingkup.PRIBADI, BigDecimal.valueOf(10000000), today));
        assertThat(splits).hasSize(3);
        assertThat(splits).extracting(SplitAllocation::nominalIdr)
                .containsExactly(
                        new BigDecimal("5000000.00"),
                        new BigDecimal("3000000.00"),
                        new BigDecimal("2000000.00")
                );

        // Savings target received 2,000,000
        BigDecimal saved = db.queryForObject("select terkumpul_idr from target_tabungan where nama='Dana Darurat'", BigDecimal.class);
        assertThat(saved).isEqualByComparingTo("2000000");

        // Monthly budget ceiling is 5,000,000 + 3,000,000 = 8,000,000
        var summary = controller.summary(Lingkup.PRIBADI, "2026-12");
        assertThat(summary.totalPlafonIdr()).isEqualByComparingTo("8000000.00");
        assertThat(summary.status()).isEqualTo(StatusAnggaran.AMAN);
        assertThat(summary.warna()).isEqualTo("GREEN");
    }

    @Test void fixedModeSplitAndThresholdBoundaryTransitions69_70_89_90_105() {
        var admin = user("admin");
        var current = mock(CurrentUser.class);
        when(current.getUser()).thenReturn(admin);

        var service = new AnggaranService(db);
        var controller = new AnggaranController(service, current, db);
        String ym = YearMonth.of(2026, 12).toString();
        LocalDate txDate = LocalDate.of(2026, 12, 10);

        // Test TETAP (fixed nominal) allocation rules
        controller.saveRules(new SaveRulesRequest(Lingkup.PRIBADI, List.of(
                new RuleInput("Kebutuhan Pokok", Peran.KEBUTUHAN, Mode.TETAP, BigDecimal.valueOf(600000), null, true),
                new RuleInput("Hiburan", Peran.KEINGINAN, Mode.TETAP, BigDecimal.valueOf(400000), null, true),
                new RuleInput("Simpanan", Peran.TABUNGAN, Mode.TETAP, BigDecimal.valueOf(500000), null, true)
        )));
        var fixedSplits = controller.apply(new ApplySplitRequest(Lingkup.PRIBADI, BigDecimal.valueOf(2000000), txDate));
        assertThat(fixedSplits).extracting(SplitAllocation::nominalIdr)
                .containsExactly(
                        new BigDecimal("600000.00"),
                        new BigDecimal("400000.00"),
                        new BigDecimal("500000.00")
                );

        // Plafon is now 600,000 + 400,000 = 1,000,000. Verify exact boundaries: 69%, 70%, 89%, 90%, 105%
        record Case(int expense, StatusAnggaran expectedStatus, String expectedColor) {}
        var cases = List.of(
                new Case(690000, StatusAnggaran.AMAN, "GREEN"),
                new Case(700000, StatusAnggaran.WASPADA, "AMBER"),
                new Case(890000, StatusAnggaran.WASPADA, "AMBER"),
                new Case(900000, StatusAnggaran.KRITIS, "RED"),
                new Case(1050000, StatusAnggaran.KRITIS, "RED")
        );

        for (Case c : cases) {
            db.update("delete from transaksi where user_id=?", admin.getId());
            db.update("""
                insert into transaksi(user_id,tanggal,jenis,kategori,deskripsi,jumlah,created_at,updated_at)
                values(?,?,?,?,?,?,?,?)
                """, admin.getId(), txDate, "PENGELUARAN", "Belanja", "Uji " + c.expense(),
                    BigDecimal.valueOf(c.expense()), LocalDateTime.now(), LocalDateTime.now());
            var s = controller.summary(Lingkup.PRIBADI, ym);
            assertThat(s.status()).as("status at %s", c.expense()).isEqualTo(c.expectedStatus());
            assertThat(s.warna()).as("color at %s", c.expense()).isEqualTo(c.expectedColor());
        }

        // Invalid thresholds rejected (1 <= waspada < kritis <= 100)
        assertThatThrownBy(() -> controller.saveThresholds(new ThresholdRequest(Lingkup.PRIBADI, 90, 70, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.saveThresholds(new ThresholdRequest(Lingkup.PRIBADI, 0, 90, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.saveThresholds(new ThresholdRequest(Lingkup.PRIBADI, 70, 101, null)))
                .isInstanceOf(IllegalArgumentException.class);

        // Over 100% percentage rule rejected
        assertThatThrownBy(() -> controller.saveRules(new SaveRulesRequest(Lingkup.PRIBADI, List.of(
                new RuleInput("A", Peran.KEBUTUHAN, Mode.PERSEN, BigDecimal.valueOf(60), null, true),
                new RuleInput("B", Peran.KEINGINAN, Mode.PERSEN, BigDecimal.valueOf(50), null, true)
        )))).isInstanceOf(IllegalArgumentException.class);
    }
}
