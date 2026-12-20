package com.example.Keuangan.service;

import com.example.Keuangan.controller.TabunganController;
import com.example.Keuangan.controller.TabunganController.*;
import com.example.Keuangan.entity.User;
import com.example.Keuangan.repository.UserRepository;
import com.example.Keuangan.security.CurrentUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@DataJpaTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
@Sql(
        scripts = {
                "classpath:db/migration/V6__Kita.sql",
                "classpath:db/migration/V9__Savings_and_usd_rate.sql"
        },
        executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS
)
class TabunganServiceTest {
    @Autowired UserRepository users;
    @Autowired JdbcTemplate db;

    User user(String name) {
        return users.saveAndFlush(User.builder().username(name).email(name + "@gmail.com").password("!google-only").build());
    }

    @Test void usdRateIncrease10PercentAdjustsTargetAndSupportsResetAndManualFallback() {
        var admin = user("admin");
        var current = mock(CurrentUser.class);
        when(current.getUser()).thenReturn(admin);

        var rateService = new ExchangeRateService(db, null);
        var controller = new TabunganController(db, current, rateService);

        // 1. Set manual USD/IDR rate to 10,000 and create USD-linked target of 1,000,000
        var initialRate = controller.setManualRate(new ManualRateRequest(BigDecimal.valueOf(10000)));
        assertThat(initialRate.sumber()).isEqualTo("MANUAL");
        assertThat(initialRate.nilai()).isEqualByComparingTo("10000");

        controller.create(new TargetRequest(Lingkup.PRIBADI, "Dana Darurat", BigDecimal.valueOf(1000000), true, true, null));
        long createdId = controller.list(Lingkup.PRIBADI).items().getFirst().id();
        controller.sisihkan(createdId, new AmountRequest(BigDecimal.valueOf(500000)));

        // 2. Increase USD/IDR rate by 10% to 11,000 -> adjusted target becomes 1,100,000 and saved becomes 550,000 (+10%)
        controller.setManualRate(new ManualRateRequest(BigDecimal.valueOf(11000)));
        var summary = controller.list(Lingkup.PRIBADI);
        assertThat(summary.items()).hasSize(1);
        var item = summary.items().getFirst();
        assertThat(item.targetDisesuaikanIdr()).isEqualByComparingTo("1100000.00");
        assertThat(item.terkumpulDisesuaikanIdr()).isEqualByComparingTo("550000.00");
        assertThat(summary.savedLocked()).isEqualByComparingTo("550000.00");
        assertThat(item.deltaPersen()).isEqualByComparingTo("10.00");

        // 3. Reset reference rate to current (11,000) -> adjusted target returns to 1,000,000 (0% delta)
        controller.resetKurs(item.id());
        var afterReset = controller.list(Lingkup.PRIBADI).items().getFirst();
        assertThat(afterReset.kursAcuanUsd()).isEqualByComparingTo("11000");
        assertThat(afterReset.targetDisesuaikanIdr()).isEqualByComparingTo("1000000.00");
        assertThat(afterReset.deltaPersen()).isEqualByComparingTo("0.00");

        // 4. Rate drop does not lower target below base target
        assertThat(ExchangeRateService.calculateAdjustedTarget(
                BigDecimal.valueOf(1000000), true, BigDecimal.valueOf(11000), BigDecimal.valueOf(9000)))
                .isEqualByComparingTo("1000000.00");
    }

    @Test void separatesAvailableAndSavedBalancesAndHandlesSisihkanTarik() {
        var admin = user("admin");
        var current = mock(CurrentUser.class);
        when(current.getUser()).thenReturn(admin);

        var rateService = new ExchangeRateService(db, null);
        rateService.setManualUsdIdrRate(BigDecimal.valueOf(16000));
        var controller = new TabunganController(db, current, rateService);

        // Seed personal income of 2,000,000
        db.update("""
            insert into transaksi(user_id,tanggal,jenis,kategori,deskripsi,jumlah,created_at,updated_at)
            values(?,?,?,?,?,?,?,?)
            """, admin.getId(), LocalDate.now(), "PEMASUKAN", "Gaji", "Gaji Bulanan",
                BigDecimal.valueOf(2000000), LocalDateTime.now(), LocalDateTime.now());

        controller.create(new TargetRequest(Lingkup.PRIBADI, "Laptop", BigDecimal.valueOf(5000000), true, false, null));
        long targetId = controller.list(Lingkup.PRIBADI).items().getFirst().id();

        // Sisihkan 600,000 -> Total 2,000,000, Saved 600,000, Available 1,400,000
        controller.sisihkan(targetId, new AmountRequest(BigDecimal.valueOf(600000)));
        var s1 = controller.list(Lingkup.PRIBADI);
        assertThat(s1.totalSaldo()).isEqualByComparingTo("2000000");
        assertThat(s1.savedLocked()).isEqualByComparingTo("600000");
        assertThat(s1.availableSaldo()).isEqualByComparingTo("1400000");

        // Tarik 200,000 -> Saved 400,000, Available 1,600,000
        controller.tarik(targetId, new AmountRequest(BigDecimal.valueOf(200000)));
        var s2 = controller.list(Lingkup.PRIBADI);
        assertThat(s2.savedLocked()).isEqualByComparingTo("400000");
        assertThat(s2.availableSaldo()).isEqualByComparingTo("1600000");

        // Over-withdraw fails
        assertThatThrownBy(() -> controller.tarik(targetId, new AmountRequest(BigDecimal.valueOf(500000))))
                .isInstanceOf(IllegalArgumentException.class);

        // Delete target restores full available balance
        controller.delete(targetId);
        var s3 = controller.list(Lingkup.PRIBADI);
        assertThat(s3.savedLocked()).isEqualByComparingTo("0");
        assertThat(s3.availableSaldo()).isEqualByComparingTo("2000000");
    }

    @Test void exchangeRateServiceFetchesOpenErApiAndFallsBackOnError() {
        var rateService = new ExchangeRateService(db, null);

        var okBuilder = RestClient.builder();
        var okServer = MockRestServiceServer.bindTo(okBuilder).build();
        okServer.expect(requestTo("https://open.er-api.com/v6/latest/USD"))
                .andRespond(withSuccess("{\"result\":\"success\",\"base_code\":\"USD\",\"rates\":{\"IDR\":16250.5}}", APPLICATION_JSON));
        var okClient = okBuilder.build();
        try (var factory = mockStatic(RestClient.class)) {
            factory.when(RestClient::create).thenReturn(okClient);
            var info = rateService.getUsdIdrRate();
            assertThat(info.sumber()).isEqualTo("OPEN_ER_API");
            assertThat(info.nilai()).isEqualByComparingTo("16250.5000");
            okServer.verify();
        }

        // Clear cache and test fallback when external API fails
        db.update("delete from kurs_cache");
        var failBuilder = RestClient.builder();
        var failServer = MockRestServiceServer.bindTo(failBuilder).build();
        failServer.expect(requestTo("https://open.er-api.com/v6/latest/USD"))
                .andRespond(withServerError());
        var failClient = failBuilder.build();
        try (var factory = mockStatic(RestClient.class)) {
            factory.when(RestClient::create).thenReturn(failClient);
            var fallback = rateService.getUsdIdrRate();
            assertThat(fallback.sumber()).isEqualTo("DEFAULT");
            assertThat(fallback.nilai()).isEqualByComparingTo("16000.0000");
            failServer.verify();
        }
    }
}
