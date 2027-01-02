# Indeks Rancangan Pengembangan Keuangan & Dompet Kita

Dokumen ini adalah daftar isi utama. Setiap tahap dipecah ke file terpisah agar sesi pengerjaan tetap fokus dan **hemat token** (cukup arahkan AI ke 1 file tahap saja).

## Status Audit Fitur Eksisting

| No | Fitur | Status Saat Ini | Masuk Tahap |
|---|---|---|---|
| 1 | Dompet Bersama pakai Tabel + Update & Delete (bukan Card) | **Sudah Ada (~95%)** | [Tahap 1](tahap-1-dompet-kita-dan-navigasi.md) |
| 3 | Arus Kas + Kategori di Dompet Bersama | **Sebagian (~35%)** | [Tahap 1](tahap-1-dompet-kita-dan-navigasi.md) |
| 8 | Bar `admin` di navbar diganti `Profile` | **Perlu Ubah UI** | [Tahap 1](tahap-1-dompet-kita-dan-navigasi.md) |
| 9 | Pindah bulan langsung memperbarui tampilan halaman | **Bug Sinkronisasi** | [Tahap 1](tahap-1-dompet-kita-dan-navigasi.md) |
| 10 | Uang masuk Dompet Kita memotong saldo Dompet Pribadi | **Belum Ada (0%)** | [Tahap 1](tahap-1-dompet-kita-dan-navigasi.md) |
| 2 | Target Uang Save (memisahkan uang tabungan dari saldo utama) | **Sebagian (~50%)** | [Tahap 2](tahap-2-target-save-dan-kurs-usd.md) |
| 6 | Reset & penyesuaian target tabungan berdasar kenaikan % kurs USD | **Belum Ada (0%)** | [Tahap 2](tahap-2-target-save-dan-kurs-usd.md) |
| 4 | Alokasi Otomatis (Auto-Split `%` atau nominal tetap) | **Belum Ada (0%)** | [Tahap 3](tahap-3-auto-split-dan-early-warning.md) |
| 7 | Early Warning "Mendekati Boros" (Hijau / Kuning / Merah bisa diset) | **Belum Ada (0%)** | [Tahap 3](tahap-3-auto-split-dan-early-warning.md) |
| 5 | Catatan / Note untuk plan & feedback fitur ke depan | **Selesai lokal (tes dan build lulus)** | [Tahap 4](tahap-4-catatan-feedback.md) |
| 11 | Upload & Scan Struk Otomatis via Gemini API (`Preview & Edit`) | **Selesai lokal (tes dan build lulus)** | [Tahap 6](tahap-6-upload-struk-gemini.md) |
| - | Audit CI/CD Gabungan (Sonar `>= 80%`, Snyk, Trivy) & Deploy VPS | **Tahap Akhir** | [Tahap 5](tahap-5-verifikasi-dan-deploy.md) |

## Cara Eksekusi Hemat Token
1. Jalankan `/compact` atau buka sesi chat baru sebelum memulai tahap berikutnya.
2. Kirim perintah singkat menunjuk langsung 1 file, contoh:
   > `Kerjakan plan/tahap-1-dompet-kita-dan-navigasi.md, jalankan test terkait, lalu commit.`
