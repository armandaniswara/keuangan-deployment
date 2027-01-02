package com.example.Keuangan.controller;

import com.example.Keuangan.dto.ReceiptScanResponse;
import com.example.Keuangan.dto.ReceiptScanResponse.ReceiptItem;
import com.example.Keuangan.entity.JenisTransaksi;
import com.example.Keuangan.service.ReceiptScannerService;
import com.example.Keuangan.service.ReceiptScannerService.ReceiptScanException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ReceiptController.class, excludeAutoConfiguration = {
        org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration.class,
        org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration.class,
        org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration.class,
        org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration.class
})
@Import(GlobalExceptionHandler.class)
class ReceiptControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    ReceiptScannerService receiptScannerService;

    @MockitoBean
    com.example.Keuangan.config.JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    com.example.Keuangan.config.JwtProperties jwtProperties;

    @MockitoBean
    com.example.Keuangan.service.TokenBlacklistService tokenBlacklistService;

    @MockitoBean
    com.example.Keuangan.repository.UserRepository userRepository;

    @Test
    void scanStruk_returnsExtractedReceiptJson() throws Exception {
        var response = new ReceiptScanResponse(
                true,
                "Alfamart",
                LocalDate.of(2027, 1, 2),
                JenisTransaksi.PENGELUARAN,
                2L,
                "Makanan & Minuman",
                new BigDecimal("19000"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                "QRIS",
                List.of(new ReceiptItem("Roti", BigDecimal.ONE, new BigDecimal("19000"), new BigDecimal("19000"))),
                "Belanja Alfamart",
                "1x Roti (19000) | Pembayaran: QRIS",
                "gemini-3.5-flash-lite",
                false
        );
        when(receiptScannerService.scan(any(), any())).thenReturn(response);

        var file = new MockMultipartFile("file", "struk.jpg", "image/jpeg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
        mockMvc.perform(multipart("/api/v1/transaksi/scan-struk").file(file).param("prompt", "ambil roti saja"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.merchant").value("Alfamart"))
                .andExpect(jsonPath("$.total").value(19000))
                .andExpect(jsonPath("$.kategoriId").value(2))
                .andExpect(jsonPath("$.items[0].nama").value("Roti"));
    }

    @Test
    void scanStruk_mapsReceiptScanExceptions() throws Exception {
        var file = new MockMultipartFile("file", "bad.txt", "text/plain", "oops".getBytes());

        doThrow(new ReceiptScanException(HttpStatus.BAD_REQUEST, "Format file harus berupa gambar JPG, PNG, atau WebP."))
                .when(receiptScannerService).scan(any(), any());
        mockMvc.perform(multipart("/api/v1/transaksi/scan-struk").file(file))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Format file harus berupa gambar JPG, PNG, atau WebP."));

        doThrow(new ReceiptScanException(HttpStatus.UNPROCESSABLE_ENTITY, "Gambar tidak terdeteksi sebagai struk."))
                .when(receiptScannerService).scan(any(), any());
        mockMvc.perform(multipart("/api/v1/transaksi/scan-struk").file(file))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("Gambar tidak terdeteksi sebagai struk."));

        doThrow(new ReceiptScanException(HttpStatus.SERVICE_UNAVAILABLE, "GEMINI_API_KEY belum dikonfigurasi."))
                .when(receiptScannerService).scan(any(), any());
        mockMvc.perform(multipart("/api/v1/transaksi/scan-struk").file(file))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("GEMINI_API_KEY belum dikonfigurasi."));
    }
}
