package com.example.Keuangan.controller;

import com.example.Keuangan.dto.KategoriResponse;
import com.example.Keuangan.entity.JenisTransaksi;
import com.example.Keuangan.service.KategoriService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/kategori")
@RequiredArgsConstructor
public class KategoriController {
    private final KategoriService service;

    @GetMapping
    public List<KategoriResponse> list(@RequestParam(required = false) JenisTransaksi jenis) {
        return service.list(jenis);
    }

    @GetMapping("/{id}")
    public ResponseEntity<KategoriResponse> detail(@PathVariable Long id) {
        return ResponseEntity.of(service.detail(id));
    }
}
