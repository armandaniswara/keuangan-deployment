package com.example.Keuangan.service;

import com.example.Keuangan.dto.KategoriResponse;
import com.example.Keuangan.entity.JenisTransaksi;
import com.example.Keuangan.entity.Kategori;
import com.example.Keuangan.repository.KategoriRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class KategoriService {
    private final KategoriRepository repository;

    public List<KategoriResponse> list(JenisTransaksi jenis) {
        var categories = jenis == null ? repository.findByAktifTrueOrderById()
                : repository.findByAktifTrueAndJenisOrderById(jenis);
        return categories.stream().map(KategoriResponse::from).toList();
    }

    public Optional<KategoriResponse> detail(Long id) {
        return repository.findById(id).filter(Kategori::isAktif).map(KategoriResponse::from);
    }

    public Kategori resolve(Long id, String nama, JenisTransaksi jenis, Long previousId) {
        if (id == null && (nama == null || nama.isBlank())) {
            throw new IllegalArgumentException("Kategori wajib dipilih");
        }
        // Older clients send a name instead of an ID.
        var match = id == null ? repository.findByJenisAndNamaIgnoreCase(jenis, nama.trim())
                               : repository.findById(id);
        return match.filter(k -> k.getJenis() == jenis)
                .filter(k -> k.isAktif() || k.getId().equals(previousId))
                .orElseThrow(() -> new IllegalArgumentException("Kategori tidak tersedia untuk jenis transaksi ini"));
    }
}
