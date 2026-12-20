# Tahap 4: Modul Catatan Ide & Feedback Pengembangan (`Plan / Notes`)

**Fitur tercakup:** #5

## 1. Tujuan & Perubahan Spesifik
1. **Catatan Ide & Feedback Terpisah dari Surat Cinta (`PESAN`):**
   - Migrasi `src/main/resources/db/migration/V11__Feature_notes.sql`:
     - Tabel `catatan_fitur` (`id`, `user_id`, `judul`, `isi`, `kategori` `IDE_FITUR|KEBUTUHAN|BUG`, `prioritas` `RENDAH|SEDANG|TINGGI`, `status` `BARU|DIRENCANAKAN|SELESAI`, `created_at`, `updated_at`).
   - Endpoint CRUD ringkas `FeatureNoteController.java` (`/api/v1/notes`: `GET`, `POST`, `PUT /{id}`, `DELETE /{id}`).
2. **UI Ringan & Praktis (`FeatureNotesModal.vue`):**
   - Tambahkan tombol ikon catatan di navbar `Dashboard.vue` (di samping tombol `Profile` dan `ThemeToggle`).
   - Dukung tambah/edit/hapus catatan, filter status (`Semua`, `Baru`, `Direncanakan`, `Selesai`), serta tombol **"Salin Markdown"** agar daftar ide/feedback dari produksi bisa langsung di-paste ke sesi pengembangan berikutnya.

## 2. Daftar File yang Disentuh
- `src/main/resources/db/migration/V11__Feature_notes.sql` *(baru)*
- `src/main/java/com/example/Keuangan/controller/FeatureNoteController.java` *(baru)*
- `src/test/java/com/example/Keuangan/controller/FeatureNoteControllerTest.java` *(baru)*
- `frontend/src/components/ui/FeatureNotesModal.vue` *(baru)*
- `frontend/src/views/Dashboard.vue`, `frontend/src/services/api.ts`, `frontend/tests/finance.spec.js`

## 3. Kriteria Selesai (Verifikasi)
- CRUD backend & filter status teruji di `FeatureNoteControllerTest`.
- UI modal Notes (tambah, ubah status, salin Markdown, hapus) teruji di `finance.spec.js` dan build lulus tanpa error.
