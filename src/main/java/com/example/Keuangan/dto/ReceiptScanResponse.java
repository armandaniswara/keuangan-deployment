package com.example.Keuangan.dto;

import com.example.Keuangan.entity.JenisTransaksi;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ReceiptScanResponse(
        boolean isReceipt,
        String merchant,
        LocalDate tanggal,
        JenisTransaksi jenis,
        Long kategoriId,
        String kategori,
        BigDecimal total,
        BigDecimal pajak,
        BigDecimal diskon,
        String metodePembayaran,
        List<ReceiptItem> items,
        String judulSaran,
        String deskripsiSaran,
        String modelUsed,
        boolean cached
) {
    public ReceiptScanResponse withCached(boolean cachedFlag) {
        return new ReceiptScanResponse(
                isReceipt, merchant, tanggal, jenis, kategoriId, kategori,
                total, pajak, diskon, metodePembayaran, items,
                judulSaran, deskripsiSaran, modelUsed, cachedFlag
        );
    }

    public record ReceiptItem(
            String nama,
            BigDecimal qty,
            BigDecimal hargaSatuan,
            BigDecimal subtotal
    ) {}
}
