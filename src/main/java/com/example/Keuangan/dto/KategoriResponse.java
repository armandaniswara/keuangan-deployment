package com.example.Keuangan.dto;

import com.example.Keuangan.entity.JenisTransaksi;
import com.example.Keuangan.entity.Kategori;

public record KategoriResponse(Long id, String nama, JenisTransaksi jenis, String icon, String warna, boolean aktif) {
    public static KategoriResponse from(Kategori k) {
        return new KategoriResponse(k.getId(), k.getNama(), k.getJenis(), k.getIcon(), k.getWarna(), k.isAktif());
    }
}
