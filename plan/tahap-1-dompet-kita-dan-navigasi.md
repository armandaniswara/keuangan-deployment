# Tahap 1: Tabel, Kategori, Arus Kas Dompet Kita, Transfer Saldo, Navbar Profile & Fix Pindah Bulan

**Fitur tercakup:** #1, #3, #8, #9, #10

## 1. Tujuan & Perubahan Spesifik
1. **Tabel + Edit/Hapus Dompet Bersama (#1) & Kategori + Arus Kas (#3):**
   - Migrasi `src/main/resources/db/migration/V8__Kita_categories_and_transfer.sql`: tambahkan kolom `kategori_id BIGINT REFERENCES kategori(id)`, `kategori VARCHAR(100)`, dan `sumber_transaksi_id BIGINT REFERENCES transaksi(id) ON DELETE SET NULL` pada tabel `cerita`.
   - Reuse tabel master `kategori` (`V3`/`V4`) dan komponen `FinanceCharts.vue` (tanpa membuat komponen chart baru).
   - Pada `Kita.vue`, pertahankan layout **Tabel responsif (`kita-table`)** untuk *Dompet kita* (bukan card), tambahkan kolom Kategori, kotak pencarian, filter jenis/kategori, dan pasang `<FinanceCharts>` di bawah `<PeriodSummary>`.
2. **Transfer Otomatis Dompet Pribadi -> Dompet Kita (#10):**
   - Saat user menambah `MASUK` di Dompet Kita (dengan checkbox default aktif *"Ambil dari Dompet Pribadi"*):
     - Di dalam 1 `@Transactional` di `KitaController.java`, otomatis buat transaksi `PENGELUARAN` pada tabel `transaksi` milik user yang login sebesar nominal yang sama (`deskripsi = "Transfer ke Dompet Kita: <judul>"`), lalu simpan ID-nya ke `cerita.sumber_transaksi_id`.
     - Saat catatan `MASUK` di-**edit** (`PUT /entries/{id}`), transaksi pasangan di `transaksi` ikut diperbarui.
     - Saat catatan `MASUK` di-**hapus** (`DELETE /entries/{id}`), transaksi pasangan di `transaksi` ikut dihapus agar saldo pribadi kembali utuh.
3. **Navbar `admin` -> `Profile` (#8):**
   - Di `Dashboard.vue` (baris 177-182), ganti blok teks statis `{{ currentUser?.username }}` (`admin`) menjadi tombol interaktif **`Profile`** (`aria-label="Buka profil"`) yang membuka modal ringkasan profil user.
4. **Sinkronisasi Reaktif Saat Pindah Bulan (#9):**
   - Di `Dashboard.vue`, hubungkan `selectedMonth` ke `filteredTransactions` dan `PeriodSummary.vue` agar begitu pengguna mengganti bulan, grafik, ringkasan, dan tabel `Riwayat transaksi` langsung ter-update bersamaan tanpa terasa tidak refresh (sediakan opsi *"Semua bulan"*).

## 2. Daftar File yang Disentuh
- `src/main/resources/db/migration/V8__Kita_categories_and_transfer.sql` *(baru)*
- `src/main/java/com/example/Keuangan/controller/KitaController.java`
- `src/test/java/com/example/Keuangan/service/KitaRoomTest.java`
- `frontend/src/views/Kita.vue`
- `frontend/src/views/Dashboard.vue`
- `frontend/src/components/charts/PeriodSummary.vue`
- `frontend/tests/finance.spec.js`

## 3. Kriteria Selesai (Verifikasi)
- `mvn -o -B -ntp test -Dtest=KitaRoomTest` lulus (termasuk uji atomik transfer Dompet Pribadi <-> Dompet Kita saat tambah/edit/hapus).
- `cd frontend && npm test && npm run build` lulus dengan coverage `>= 80%`.
- Tampilan lokal (`127.0.0.1:5173`) terverifikasi: Dompet Kita berbentuk tabel, navbar menampilkan `Profile`, pindah bulan langsung memperbarui tabel & grafik, dan tambah `Uang masuk` di Dompet Kita memotong saldo Dompet Pribadi.
