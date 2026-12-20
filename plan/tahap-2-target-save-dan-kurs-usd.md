# Tahap 2: Target Uang Save Terpisah & Penyesuaian Kurs Dolar (USD/IDR)

**Fitur tercakup:** #2, #6

## 1. Tujuan & Perubahan Spesifik
1. **Target Uang Save Terpisah dari Saldo Utama (#2):**
   - Migrasi `src/main/resources/db/migration/V9__Savings_and_usd_rate.sql`:
     - Tabel `target_tabungan` (`id`, `user_id`, `lingkup` `PRIBADI|KITA`, `nama`, `target_dasar_idr`, `terkumpul_idr`, `kunci_saldo` boolean default `true`, `pakai_kurs_usd` boolean default `false`, `kurs_acuan_usd`, `aktif`, `created_at`).
     - Tabel `kurs_cache` (`pasangan` PK `'USD_IDR'`, `nilai`, `sumber`, `updated_at`).
   - Tampilkan **3 angka saldo jelas** pada header Dompet Pribadi & Dompet Kita:
     - **Saldo Bebas Pakai (`Available`):** `Total Saldo - Dana Tabungan Terkunci`
     - **Dana Ditabung (`Saved`):** Total `terkumpul_idr` dari target yang mengaktifkan `kunci_saldo`
     - **Total Kekayaan (`Total`):** `Available + Saved`
   - Aksi cepat *Sisihkan Dana* dan *Tarik Kembali* yang langsung memperbarui saldo tersedia tanpa merusak riwayat transaksi.
2. **Reset & Penyesuaian Target Save Berdasarkan Kurs USD/IDR (#6):**
   - Service `ExchangeRateService.java`: mengambil kurs `USD -> IDR` dari API publik bebas API key (mis. `https://api.frankfurter.dev/v1/latest?base=USD&symbols=IDR`), di-cache di Redis + tabel `kurs_cache` selama 12 jam, plus fallback input kurs manual jika layanan eksternal sedang tidak tersedia.
   - Rumus penyesuaian saat kurs naik:
     - $\Delta\% = \frac{K_{\text{baru}} - K_{\text{acuan}}}{K_{\text{acuan}}} \times 100\%$
     - $\text{Target Disesuaikan} = \text{Target Dasar} \times \max(1,\; 1 + \frac{K_{\text{baru}} - K_{\text{acuan}}}{K_{\text{acuan}}})$
     - Contoh: kurs acuan `10.000`, target dasar `1.000.000`. Jika kurs naik `10%` ke `11.000`, target yang harus di-save otomatis naik `10%` menjadi `1.100.000`.
   - Sediakan tombol **"Reset Acuan Kurs ke Kurs Saat Ini"** di UI pengaturan target tabungan.

## 2. Daftar File yang Disentuh
- `src/main/resources/db/migration/V9__Savings_and_usd_rate.sql` *(baru)*
- `src/main/java/com/example/Keuangan/service/ExchangeRateService.java` *(baru)*
- `src/main/java/com/example/Keuangan/controller/TabunganController.java` *(baru)*
- `src/test/java/com/example/Keuangan/service/TabunganServiceTest.java` *(baru)*
- `frontend/src/components/ui/SavingsPanel.vue` *(baru)*
- `frontend/src/views/Dashboard.vue`, `frontend/src/views/Kita.vue`, `frontend/src/services/api.ts`, `frontend/tests/finance.spec.js`

## 3. Kriteria Selesai (Verifikasi)
- Unit test backend memverifikasi kalkulasi kenaikan `10%` kurs USD -> target naik `10%`, fallback kurs manual, reset acuan kurs, dan pemisahan `Available` vs `Saved`.
- `npm test && npm run build` lulus dengan coverage `>= 80%`.
