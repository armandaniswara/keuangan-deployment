package com.example.Keuangan.repository;

import com.example.Keuangan.dto.KategoriTotal;
import com.example.Keuangan.entity.JenisTransaksi;
import com.example.Keuangan.entity.Transaksi;
import com.example.Keuangan.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
class TransaksiRepositoryTest {

    @Autowired
    TransaksiRepository transaksiRepository;

    @Autowired
    UserRepository userRepository;

    private User testUser;
    private User otherUser;

    @BeforeEach
    void setUp() {
        testUser = new User();
        testUser.setUsername("testuser");
        testUser.setEmail("test@example.com");
        testUser.setPassword("password");
        testUser = userRepository.save(testUser);

        otherUser = new User();
        otherUser.setUsername("otheruser");
        otherUser.setEmail("other@example.com");
        otherUser.setPassword("password");
        otherUser = userRepository.save(otherUser);

        // Create test transactions
        Transaksi t1 = new Transaksi();
        t1.setUser(testUser);
        t1.setTanggal(LocalDate.of(2024, 1, 15));
        t1.setJenis(JenisTransaksi.PEMASUKAN);
        t1.setKategori("Gaji");
        t1.setDeskripsi("Gaji Januari");
        t1.setJumlah(new BigDecimal("5000000"));
        transaksiRepository.save(t1);

        Transaksi t2 = new Transaksi();
        t2.setUser(testUser);
        t2.setTanggal(LocalDate.of(2024, 1, 20));
        t2.setJenis(JenisTransaksi.PENGELUARAN);
        t2.setKategori("Makanan");
        t2.setDeskripsi("Belanja bulanan");
        t2.setJumlah(new BigDecimal("2000000"));
        transaksiRepository.save(t2);

        Transaksi t3 = new Transaksi();
        t3.setUser(testUser);
        t3.setTanggal(LocalDate.of(2024, 2, 10));
        t3.setJenis(JenisTransaksi.PEMASUKAN);
        t3.setKategori("Bonus");
        t3.setDeskripsi("Bonus tahunan");
        t3.setJumlah(new BigDecimal("10000000"));
        transaksiRepository.save(t3);

        Transaksi t4 = new Transaksi();
        t4.setUser(otherUser);
        t4.setTanggal(LocalDate.of(2024, 1, 15));
        t4.setJenis(JenisTransaksi.PEMASUKAN);
        t4.setKategori("Gaji");
        t4.setJumlah(new BigDecimal("6000000"));
        transaksiRepository.save(t4);
    }

    @Test
    void findByUserIdOrderByTanggalDescIdDesc_shouldReturnPagedResults() {
        Page<Transaksi> page = transaksiRepository.findByUserIdOrderByTanggalDescIdDesc(testUser.getId(), PageRequest.of(0, 10));

        assertThat(page.getContent()).hasSize(3);
        assertThat(page.getContent().get(0).getTanggal()).isEqualTo(LocalDate.of(2024, 2, 10));
        assertThat(page.getContent().get(1).getTanggal()).isEqualTo(LocalDate.of(2024, 1, 20));
        assertThat(page.getContent().get(2).getTanggal()).isEqualTo(LocalDate.of(2024, 1, 15));
    }

    @Test
    void findTop10ByUserIdOrderByTanggalDescIdDesc_shouldReturnTop10() {
        List<Transaksi> result = transaksiRepository.findTop10ByUserIdOrderByTanggalDescIdDesc(testUser.getId());

        assertThat(result).hasSize(3);
        assertThat(result.get(0).getTanggal()).isEqualTo(LocalDate.of(2024, 2, 10));
    }

    @Test
    void totalByJenisAndUserId_shouldReturnSumForPeriod() {
        BigDecimal result = transaksiRepository.totalByJenisAndUserId(
                testUser.getId(),
                JenisTransaksi.PEMASUKAN,
                LocalDate.of(2024, 1, 1),
                LocalDate.of(2024, 1, 31)
        );

        assertThat(result).isEqualByComparingTo("5000000");
    }

    @Test
    void totalByJenisAndUserId_shouldReturnZeroWhenNoData() {
        BigDecimal result = transaksiRepository.totalByJenisAndUserId(
                testUser.getId(),
                JenisTransaksi.PENGELUARAN,
                LocalDate.of(2024, 2, 1),
                LocalDate.of(2024, 2, 28)
        );

        assertThat(result).isEqualByComparingTo("0");
    }

    @Test
    void totalByJenisSemuaAndUserId_shouldReturnTotalSum() {
        BigDecimal pemasukan = transaksiRepository.totalByJenisSemuaAndUserId(testUser.getId(), JenisTransaksi.PEMASUKAN);
        BigDecimal pengeluaran = transaksiRepository.totalByJenisSemuaAndUserId(testUser.getId(), JenisTransaksi.PENGELUARAN);

        assertThat(pemasukan).isEqualByComparingTo("15000000");
        assertThat(pengeluaran).isEqualByComparingTo("2000000");
    }

    @Test
    void totalPerKategoriByUserId_shouldReturnGroupedSum() {
        List<KategoriTotal> result = transaksiRepository.totalPerKategoriByUserId(
                testUser.getId(),
                JenisTransaksi.PEMASUKAN,
                LocalDate.of(2024, 1, 1),
                LocalDate.of(2024, 12, 31)
        );

        assertThat(result).hasSize(2);
        assertThat(result.get(0).kategori()).isEqualTo("Bonus");
        assertThat(result.get(0).total()).isEqualByComparingTo("10000000");
        assertThat(result.get(1).kategori()).isEqualTo("Gaji");
        assertThat(result.get(1).total()).isEqualByComparingTo("5000000");
    }

    @Test
    void existsByIdAndUserId_shouldReturnTrueWhenExists() {
        Transaksi saved = transaksiRepository.findAll().get(0);

        boolean exists = transaksiRepository.existsByIdAndUserId(saved.getId(), testUser.getId());

        assertThat(exists).isTrue();
    }

    @Test
    void existsByIdAndUserId_shouldReturnFalseWhenNotOwned() {
        Transaksi saved = transaksiRepository.findAll().get(0);

        boolean exists = transaksiRepository.existsByIdAndUserId(saved.getId(), otherUser.getId());

        assertThat(exists).isFalse();
    }

    @Test
    void findByIdAndUserId_shouldReturnTransaksiWhenOwned() {
        Transaksi saved = transaksiRepository.findAll().get(0);

        Transaksi found = transaksiRepository.findByIdAndUserId(saved.getId(), testUser.getId());

        assertThat(found).isNotNull();
        assertThat(found.getId()).isEqualTo(saved.getId());
    }

    @Test
    void findByIdAndUserId_shouldReturnNullWhenNotOwned() {
        Transaksi saved = transaksiRepository.findAll().get(0);

        Transaksi found = transaksiRepository.findByIdAndUserId(saved.getId(), otherUser.getId());

        assertThat(found).isNull();
    }
}