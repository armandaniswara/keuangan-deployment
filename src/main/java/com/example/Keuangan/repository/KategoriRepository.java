package com.example.Keuangan.repository;

import com.example.Keuangan.entity.JenisTransaksi;
import com.example.Keuangan.entity.Kategori;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface KategoriRepository extends JpaRepository<Kategori, Long> {
    List<Kategori> findByAktifTrueOrderById();
    List<Kategori> findByAktifTrueAndJenisOrderById(JenisTransaksi jenis);
    Optional<Kategori> findByJenisAndNamaIgnoreCase(JenisTransaksi jenis, String nama);
}
