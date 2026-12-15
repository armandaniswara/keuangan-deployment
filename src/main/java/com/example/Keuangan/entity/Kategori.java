package com.example.Keuangan.entity;

import jakarta.persistence.*;
import lombok.Getter;

@Entity
@Getter
public class Kategori {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String nama;
    @Enumerated(EnumType.STRING)
    private JenisTransaksi jenis;
    private String icon;
    private String warna;
    private boolean aktif;
}
