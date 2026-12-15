package com.example.Keuangan.repository;

import com.example.Keuangan.dto.KategoriTotal;
import com.example.Keuangan.entity.JenisTransaksi;
import com.example.Keuangan.entity.Transaksi;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Repository
public interface TransaksiRepository extends JpaRepository<Transaksi, Long> {

    Page<Transaksi> findByUserIdOrderByTanggalDescIdDesc(Long userId, Pageable pageable);

    List<Transaksi> findTop10ByUserIdOrderByTanggalDescIdDesc(Long userId);

    @Query("""
            select coalesce(sum(t.jumlah), 0) from Transaksi t
            where t.user.id = :userId and t.jenis = :jenis and t.tanggal between :dari and :sampai
            """)
    BigDecimal totalByJenisAndUserId(@Param("userId") Long userId,
                                     @Param("jenis") JenisTransaksi jenis,
                                     @Param("dari") LocalDate dari,
                                     @Param("sampai") LocalDate sampai);

    @Query("select coalesce(sum(t.jumlah), 0) from Transaksi t where t.user.id = :userId and t.jenis = :jenis")
    BigDecimal totalByJenisSemuaAndUserId(@Param("userId") Long userId,
                                          @Param("jenis") JenisTransaksi jenis);

    @Query("""
            select new com.example.Keuangan.dto.KategoriTotal(coalesce(k.nama, t.kategori), sum(t.jumlah))
            from Transaksi t left join t.masterKategori k
            where t.user.id = :userId and t.jenis = :jenis and t.tanggal between :dari and :sampai
            group by k.id, coalesce(k.nama, t.kategori)
            order by sum(t.jumlah) desc
            """)
    List<KategoriTotal> totalPerKategoriByUserId(@Param("userId") Long userId,
                                                 @Param("jenis") JenisTransaksi jenis,
                                                 @Param("dari") LocalDate dari,
                                                 @Param("sampai") LocalDate sampai);

    @Query("SELECT CASE WHEN COUNT(t) > 0 THEN true ELSE false END FROM Transaksi t WHERE t.id = :id AND t.user.id = :userId")
    boolean existsByIdAndUserId(@Param("id") Long id, @Param("userId") Long userId);

    @Query("SELECT t FROM Transaksi t WHERE t.id = :id AND t.user.id = :userId")
    Transaksi findByIdAndUserId(@Param("id") Long id, @Param("userId") Long userId);
}
