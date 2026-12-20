package com.example.Keuangan.service;

import com.example.Keuangan.config.DataSeeder;
import com.example.Keuangan.controller.KategoriController;
import com.example.Keuangan.controller.KitaController;
import com.example.Keuangan.controller.KitaController.*;
import com.example.Keuangan.dto.KategoriResponse;
import com.example.Keuangan.entity.JenisTransaksi;
import com.example.Keuangan.entity.Kategori;
import com.example.Keuangan.entity.User;
import com.example.Keuangan.repository.KategoriRepository;
import com.example.Keuangan.repository.TransaksiRepository;
import com.example.Keuangan.repository.UserRepository;
import com.example.Keuangan.security.CurrentUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.TimeUnit;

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
                "classpath:db/migration/V7__Google_members.sql",
                "classpath:db/migration/V8__Kita_categories_and_transfer.sql"
        },
        executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS
)
class KitaRoomTest {
    @Autowired UserRepository users;
    @Autowired TransaksiRepository transactions;
    @Autowired KategoriRepository categories;
    @Autowired JdbcTemplate db;
    final LocalDate today = LocalDate.now(ZoneId.of("Asia/Jakarta"));

    User user(String name) {
        return users.saveAndFlush(User.builder().username(name).email(name + "@gmail.com").password("!google-only").build());
    }

    @Test void giftsAndFutureLettersArePrivateAndDepositsRequireAVisibleGoal() {
        var admin = user("admin");
        var partner = user("partner");
        var current = mock(CurrentUser.class);
        var mail = new KitaMail(db);
        var room = new KitaController(db, current, mail);
        when(current.getUser()).thenReturn(partner);
        assertThatThrownBy(room::dashboard).isInstanceOf(IllegalArgumentException.class);
        db.update("update kita set pasangan=? where id=1", partner.getId());
        assertThatThrownBy(() -> room.invite(Map.of("confirm", true))).isInstanceOf(IllegalArgumentException.class);
        when(current.getUser()).thenReturn(admin);
        assertThatThrownBy(() -> room.invite(Map.of("confirm", false))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> room.invite(Map.of("confirm", true))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> room.profile(new Profile("Pemilik", today, "not-jpeg")))
                .isInstanceOf(IllegalArgumentException.class);
        room.profile(new Profile("Pemilik", today.minusYears(1), ""));
        room.profile(new Profile("Pemilik", today.minusYears(1), "data:image/jpeg;base64,AA=="));
        room.add(new Entry(Kind.HADIAH, "Rahasia", today, BigDecimal.TEN, null, null));
        Long gift = db.queryForObject("select id from cerita where jenis='HADIAH'", Long.class);
        var deposit = new Entry(Kind.SETOR, "Cicilan", today, BigDecimal.ONE, gift, null);
        room.add(deposit);
        room.add(new Entry(Kind.PESAN, "Besok", today.plusDays(1), BigDecimal.ZERO, null, null));
        room.add(new Entry(Kind.PESAN, "Sekarang", today, BigDecimal.ZERO, null, null));
        assertThatThrownBy(() -> room.add(new Entry(Kind.MASUK, "InvalidParent", today, BigDecimal.ONE, gift, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat((List<?>) room.dashboard().get("items")).hasSize(4);
        when(current.getUser()).thenReturn(partner);
        assertThatThrownBy(() -> room.add(deposit)).isInstanceOf(IllegalArgumentException.class);
        var visible = (List<?>) room.dashboard().get("items");
        assertThat(visible).hasSize(1);
        var letter = (Item) visible.getFirst();
        assertThat(letter.judul()).isEqualTo("Sekarang");
        room.heart(letter.id());
        assertThat(((Item) ((List<?>) room.dashboard().get("items")).getFirst()).disukai()).isTrue();
        assertThatThrownBy(() -> room.add(new Entry(Kind.MASUK, "Zero", today, BigDecimal.ZERO, null, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> room.add(new Entry(Kind.KELUAR, "Later", today.plusDays(1), BigDecimal.ONE, null, null)))
                .isInstanceOf(IllegalArgumentException.class);

        // Partner cannot edit or delete owner's private gift, but can edit/delete shared entries
        assertThatThrownBy(() -> room.update(gift, new Entry(Kind.HADIAH, "Ubah", today, BigDecimal.TEN, null, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> room.delete(gift)).isInstanceOf(IllegalArgumentException.class);
        room.add(new Entry(Kind.MASUK, "Awal", today, BigDecimal.TEN, null, null));
        Long sharedId = db.queryForObject("select id from cerita where jenis='MASUK'", Long.class);
        room.update(sharedId, new Entry(Kind.MASUK, "Diubah", today, BigDecimal.valueOf(25), null, null));
        assertThat(db.queryForObject("select judul from cerita where id=?", String.class, sharedId)).isEqualTo("Diubah");
        room.delete(sharedId);
        assertThat(db.queryForObject("select count(*) from cerita where id=?", Integer.class, sharedId)).isZero();

        // Owner deleting a gift cascades its child deposits
        when(current.getUser()).thenReturn(admin);
        room.delete(gift);
        assertThat(db.queryForObject("select count(*) from cerita where id=? or induk=?", Integer.class, gift, gift)).isZero();
    }

    @Test void transferFromPersonalWalletCreatesUpdatesAndDeletesPairedTransaction() {
        var admin = user("admin");
        var current = mock(CurrentUser.class);
        when(current.getUser()).thenReturn(admin);
        var room = new KitaController(db, current, new KitaMail(db));

        db.update("insert into kategori(nama,jenis,icon,warna,aktif) values('Tabungan','PEMASUKAN','banknotes','#405881',true)");
        Long catId = db.queryForObject("select id from kategori where nama='Tabungan'", Long.class);

        // 1. Add MASUK with ambilDariPribadi=true -> creates paired PENGELUARAN in transaksi
        room.add(new Entry(Kind.MASUK, "Patungan Bulanan", today, BigDecimal.valueOf(500000), null, null, catId, null, true));
        Long ceritaId = db.queryForObject("select id from cerita where judul='Patungan Bulanan'", Long.class);
        Long txId = db.queryForObject("select sumber_transaksi_id from cerita where id=?", Long.class, ceritaId);
        assertThat(txId).isNotNull();
        assertThat(db.queryForObject("select kategori from cerita where id=?", String.class, ceritaId)).isEqualTo("Tabungan");
        assertThat(db.queryForObject("select jenis from transaksi where id=?", String.class, txId)).isEqualTo("PENGELUARAN");
        assertThat(db.queryForObject("select deskripsi from transaksi where id=?", String.class, txId))
                .isEqualTo("Transfer ke Dompet Kita: Patungan Bulanan");
        assertThat(db.queryForObject("select jumlah from transaksi where id=?", BigDecimal.class, txId))
                .isEqualByComparingTo(BigDecimal.valueOf(500000));

        // 2. Edit MASUK -> updates paired transaksi
        room.update(ceritaId, new Entry(Kind.MASUK, "Patungan Revisi", today.minusDays(1), BigDecimal.valueOf(750000), null, null, catId, null, true));
        assertThat(db.queryForObject("select deskripsi from transaksi where id=?", String.class, txId))
                .isEqualTo("Transfer ke Dompet Kita: Patungan Revisi");
        assertThat(db.queryForObject("select jumlah from transaksi where id=?", BigDecimal.class, txId))
                .isEqualByComparingTo(BigDecimal.valueOf(750000));

        // 3. Delete MASUK -> deletes paired transaksi
        room.delete(ceritaId);
        assertThat(db.queryForObject("select count(*) from cerita where id=?", Integer.class, ceritaId)).isZero();
        assertThat(db.queryForObject("select count(*) from transaksi where id=?", Integer.class, txId)).isZero();

        // 4. Add MASUK with ambilDariPribadi=false -> does not create transaksi
        room.add(new Entry(Kind.MASUK, "Hadiah Tunai", today, BigDecimal.valueOf(100000), null, null, null, "Lainnya", false));
        Long noTransferId = db.queryForObject("select id from cerita where judul='Hadiah Tunai'", Long.class);
        assertThat(db.queryForObject("select sumber_transaksi_id from cerita where id=?", Long.class, noTransferId)).isNull();
        assertThat(db.queryForObject("select count(*) from transaksi", Integer.class)).isZero();
    }

    @Test void invitationAndAutomaticNotificationsUseMockTransportAndCannotBeRepeated() {
        var owner = user("admin");
        var partner = user("partner");
        var mail = new KitaMail(db);
        assertThat(mail.canInvite()).isFalse();
        ReflectionTestUtils.setField(mail, "enabled", true);
        ReflectionTestUtils.setField(mail, "invitations", true);
        ReflectionTestUtils.setField(mail, "url", "https://kita.example");
        ReflectionTestUtils.setField(mail, "owner", "admin@gmail.com");
        ReflectionTestUtils.setField(mail, "partner", "partner@gmail.com");
        for (var key : List.of("client", "secret", "refresh")) {
            ReflectionTestUtils.setField(mail, key, UUID.randomUUID().toString());
        }

        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();
        server.expect(ExpectedCount.manyTimes(), requestTo("https://oauth2.googleapis.com/token"))
                .andRespond(withSuccess("{\"access_token\":\"mock\"}", APPLICATION_JSON));
        server.expect(ExpectedCount.manyTimes(), requestTo("https://gmail.googleapis.com/gmail/v1/users/me/messages/send"))
                .andRespond(withSuccess());
        var client = builder.build();
        try (var factory = mockStatic(RestClient.class)) {
            factory.when(RestClient::create).thenReturn(client);
            mail.automatic();
            assertThat(mail.canInvite()).isTrue();
            mail.invite();
            assertThat(mail.canInvite()).isFalse();
            assertThatThrownBy(mail::invite).isInstanceOf(IllegalStateException.class);

            db.update("insert into google_members(email,subject,user_id) values(?,?,?)", "admin@gmail.com", "sub-1", owner.getId());
            db.update("insert into google_members(email,subject,user_id) values(?,?,?)", "partner@gmail.com", "sub-2", partner.getId());
            db.update("update kita set mulai=? where id=1", today.minusYears(2));
            db.update("insert into cerita(anggota,jenis,judul,tanggal,jumlah) values(?,?,?,?,?)",
                    owner.getId(), "PESAN", "Halo", today, BigDecimal.ZERO);
            db.update("insert into cerita(anggota,jenis,judul,tanggal,jumlah) values(?,?,?,?,?)",
                    partner.getId(), "IMPIAN", "Rumah", today, BigDecimal.TEN);
            Long goalId = db.queryForObject("select id from cerita where jenis='IMPIAN'", Long.class);
            db.update("insert into cerita(anggota,jenis,judul,tanggal,jumlah,induk) values(?,?,?,?,?,?)",
                    partner.getId(), "SETOR", "Tabung", today, BigDecimal.ONE, goalId);
            db.update("insert into cerita(anggota,jenis,judul,tanggal,jumlah) values(?,?,?,?,?)",
                    owner.getId(), "KENCAN", "Makan malam", today.plusDays(1), BigDecimal.TEN);
            mail.automatic();
            // Running again is idempotent via kita_mail_log
            mail.automatic();
        }

        var failBuilder = RestClient.builder();
        var failServer = MockRestServiceServer.bindTo(failBuilder).build();
        failServer.expect(requestTo("https://oauth2.googleapis.com/token")).andRespond(withServerError());
        var failClient = failBuilder.build();
        db.update("delete from kita_mail_log");
        try (var factory = mockStatic(RestClient.class)) {
            factory.when(RestClient::create).thenReturn(failClient);
            assertThatThrownBy(mail::invite).isInstanceOf(IllegalStateException.class);
            failServer.verify();
        }
    }

    @Test void tokenBlacklistCategoriesAndDemoSeederBehaveDeterministically() throws Exception {
        @SuppressWarnings("unchecked")
        RedisTemplate<String, Object> redis = mock(RedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, Object> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        var blacklist = new TokenBlacklistService(redis);
        blacklist.blacklistToken("jwt-token", 5000);
        verify(ops).set(startsWith("token:blacklist:"), eq("revoked"), eq(5L), eq(TimeUnit.SECONDS));
        when(redis.hasKey(startsWith("token:blacklist:"))).thenReturn(true);
        assertThat(blacklist.isBlacklisted("jwt-token")).isTrue();
        when(ops.setIfAbsent(startsWith("refresh:used:"), eq("used"), any(Duration.class))).thenReturn(true);
        assertThat(blacklist.consumeRefreshToken("refresh-token", 10000)).isTrue();

        var catService = mock(KategoriService.class);
        db.update("insert into kategori(nama,jenis,icon,warna,aktif) values('Gaji','PEMASUKAN','banknotes','#405881',true)");
        var sample = KategoriResponse.from(categories.findAll().getFirst());
        when(catService.list(null)).thenReturn(List.of(sample));
        when(catService.detail(1L)).thenReturn(Optional.of(sample));
        when(catService.detail(99L)).thenReturn(Optional.empty());
        var controller = new KategoriController(catService);
        assertThat(controller.list(null)).containsExactly(sample);
        assertThat(controller.detail(1L).getStatusCode().value()).isEqualTo(200);
        assertThat(controller.detail(99L).getStatusCode().value()).isEqualTo(404);

        var seeder = new DataSeeder();
        ((org.springframework.boot.CommandLineRunner) Objects.requireNonNull(
                ReflectionTestUtils.invokeMethod(seeder, "initUser", users))).run();
        var demoRunner = (org.springframework.boot.CommandLineRunner) Objects.requireNonNull(
                ReflectionTestUtils.invokeMethod(seeder, "isiDataContoh", transactions, users, categories));
        demoRunner.run();
        assertThat(transactions.count()).isEqualTo(6);
        demoRunner.run();
        assertThat(transactions.count()).isEqualTo(6);
    }
}
