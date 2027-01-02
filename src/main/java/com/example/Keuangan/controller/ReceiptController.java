package com.example.Keuangan.controller;

import com.example.Keuangan.dto.ReceiptScanResponse;
import com.example.Keuangan.service.ReceiptScannerService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/transaksi")
@RequiredArgsConstructor
public class ReceiptController {

    private final ReceiptScannerService receiptScannerService;

    @PostMapping(value = "/scan-struk", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ReceiptScanResponse> scanStruk(
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "prompt", required = false) String prompt
    ) {
        return ResponseEntity.ok(receiptScannerService.scan(file, prompt));
    }
}
