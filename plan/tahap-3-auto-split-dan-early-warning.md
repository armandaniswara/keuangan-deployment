# Tahap 3: Alokasi Otomatis (Auto-Split) & Early Warning System ("Mendekati Boros")

**Fitur tercakup:** #4, #7

## 1. Tujuan & Perubahan Spesifik
1. **Alokasi Otomatis / Auto-Split Pemasukan Bulanan (#4):**
   - Migrasi `src/main/resources/db/migration/V10__Auto_split_and_budget_alerts.sql`:
     - Tabel `aturan_alokasi` (`id`, `user_id`, `lingkup` `PRIBADI|KITA`, `nama_kantong`, `peran` `TABUNGAN|KEBUTUHAN|KEINGINAN|LAINNYA`, `mode` `PERSEN|TETAP`, `nilai`, `target_tabungan_id`, `aktif`).
     - Tabel `pengaturan_ambang` (`user_id`, `lingkup`, `waspada_pct` default `70`, `kritis_pct` default `90`, `plafon_manual_idr`).
   - Seed default aturan awal: **Kebutuhan (`50%`)**, **Keinginan (`30%`)**, **Tabungan (`20%`)**, dapat diubah ke persentase lain atau nominal tetap (Rp) di menu Pengaturan Kantong.
   - Saat input pemasukan di `TransactionForm.vue` / `Kita.vue`:
     - Tampilkan checkbox **"Terapkan Auto-Split ke Kantong Anggaran"** beserta preview nominal tiap kantong secara real-time sebelum disimpan.
     - Porsi *Tabungan* otomatis menambah progres *Target Save* (Tahap 2), sedangkan porsi *Kebutuhan* & *Keinginan* otomatis menjadi plafon anggaran bulan berjalan.
2. **Peringatan "Mendekati Boros" / Threshold Alert (#7):**
   - Hitung persentase pemakaian anggaran bulan berjalan (`total_pengeluaran / total_plafon * 100%`) dan tampilkan progress bar + badge teks status (kontras WCAG AA di Light & Dark Mode):
     - `0%` s/d `< waspada_pct` (default `0-69%`): Warna **Hijau**, status **Aman**.
     - `waspada_pct` s/d `< kritis_pct` (default `70-89%`): Warna **Kuning/Amber**, status **Waspada** + banner pengingat.
     - `>= kritis_pct` (default `90-100%+`): Warna **Merah**, status **Kritis / Boros** + banner peringatan tegas.
   - Kedua angka persentase (`waspada_pct` dan `kritis_pct`) dapat diubah langsung di aplikasi (validasi `1 <= waspada_pct < kritis_pct <= 100`).

## 2. Daftar File yang Disentuh
- `src/main/resources/db/migration/V10__Auto_split_and_budget_alerts.sql` *(baru)*
- `src/main/java/com/example/Keuangan/controller/AnggaranController.java` *(baru)*
- `src/main/java/com/example/Keuangan/service/AnggaranService.java` *(baru)*
- `src/test/java/com/example/Keuangan/service/AnggaranServiceTest.java` *(baru)*
- `frontend/src/components/charts/BudgetAlertBar.vue` *(baru)*
- `frontend/src/components/transactions/TransactionForm.vue`, `frontend/src/views/Dashboard.vue`, `frontend/src/views/Kita.vue`, `frontend/tests/finance.spec.js`

## 3. Kriteria Selesai (Verifikasi)
- Unit test backend & frontend memverifikasi split `PERSEN` (20/50/30), split `TETAP`, dan batas transisi warna/status pada `69%` (Hijau/Aman), `70%` (Kuning/Waspada), `89%` (Kuning/Waspada), `90%` (Merah/Kritis), dan `105%` (Merah/Kritis).
- `npm test && npm run build` lulus dengan coverage `>= 80%`.
