package com.example.Keuangan.service;

import com.example.Keuangan.entity.User;
import com.example.Keuangan.entity.Transaksi;
import com.example.Keuangan.entity.JenisTransaksi;
import com.example.Keuangan.repository.TransaksiRepository;
import java.time.LocalDate;
import java.math.BigDecimal;
import com.example.Keuangan.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.jdbc.Sql;
import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties={"kita.owner-email=first@gmail.com","kita.partner-email=second@gmail.com"})
@Import(GoogleMembers.class)
@Sql({"classpath:db/migration/V6__Kita.sql","classpath:db/migration/V7__Google_members.sql"})
class GoogleMembersTest {
    @Autowired GoogleMembers members;
    @Autowired UserRepository users;
    @Autowired TransaksiRepository transactions;

    @Test void bindByVerifiedIdentityAndKeepOriginalId(){
        var admin=users.saveAndFlush(User.builder().username("admin").email("admin@example.com").password("old").build());
        var original = transactions.saveAndFlush(Transaksi.builder().user(admin)
                .tanggal(LocalDate.of(2020, 1, 2)).jenis(JenisTransaksi.PEMASUKAN)
                .kategori("Gaji lama").jumlah(BigDecimal.valueOf(1500000)).build());
        var owner=members.connect(new GoogleIdentity.Identity("first@gmail.com","123")).orElseThrow();
        assertThat(owner.getId()).isEqualTo(admin.getId());
        assertThat(owner.getPassword()).isEqualTo("!google-only");
        assertThat(members.connect(new GoogleIdentity.Identity("first@gmail.com","other"))).isEmpty();
        var second=new GoogleIdentity.Identity("second@gmail.com","456");
        var partner = members.connect(second).orElseThrow();
        var retained = transactions.findByIdAndUserId(original.getId(), owner.getId());
        assertThat(retained.getJumlah()).isEqualByComparingTo("1500000");
        assertThat(retained.getKategori()).isEqualTo("Gaji lama");
        assertThat(transactions.findByIdAndUserId(original.getId(), partner.getId())).isNull();
        assertThat(members.connect(second)).isPresent();
        assertThat(members.connect(new GoogleIdentity.Identity("third@gmail.com","789"))).isEmpty();
        assertThat(users.count()).isEqualTo(2);
    }
}
