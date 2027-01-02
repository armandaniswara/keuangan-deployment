# Tahap 6: Fitur Upload & Scan Struk Otomatis dengan Gemini API (`Preview & Edit`)

## 1. Tujuan & Gambaran Alur End-to-End
Menambahkan kemampuan memindai foto atau gambar struk belanja, nota restoran, invoice, maupun bukti transfer menggunakan **Gemini Interactions API (`v1/interactions`)**, lalu mengisi otomatis formulir transaksi (**Preview & Edit**) sebelum disimpan oleh pengguna ke database PostgreSQL.

```text
User pilih/foto struk (JPG/PNG/WebP)
  -> Kompresi gambar di browser (Canvas maks. 1600px, ~200-450 KB)
  -> POST /api/v1/transaksi/scan-struk (multipart/form-data + Bearer JWT)
  -> Validasi magic bytes + Rate limit & Cache SHA-256 di Redis
  -> Gemini Interactions API v1 (gemini-3.5-flash-lite + JSON Schema ketat)
  -> Pencocokan kategori aktif pengguna di Backend
  -> Form Tambah Transaksi terisi otomatis (Jenis, Kategori, Judul, Jumlah, Tanggal, Rincian Item)
  -> User cek / koreksi -> Klik Simpan -> POST /api/v1/transaksi
```

### Prinsip Desain Utama
1. **Tanpa Dependensi Maven Baru (`pom.xml` tetap bersih)**: Memakai `RestClient` bawaan Spring Boot 4 + Jackson `ObjectMapper` (pola yang sama dengan `ExchangeRateService.java`), sehingga **0 risiko CVE baru** pada pemindaian Snyk/Trivy.
2. **Tanpa Migrasi Database Baru**: Tabel `transaksi` (`V2__Create_transaksi_table.sql`) sudah memiliki kolom `deskripsi TEXT`, sehingga judul beserta rincian item struk dapat disimpan utuh tanpa mengubah skema tabel.
3. **Hemat Kuota Free Tier (`500 RPD` / `15 RPM`)**:
   - Model utama: `gemini-3.5-flash-lite` (kuota Free Tier `500 RPD`, `15 RPM`, `250K TPM`).
   - Model cadangan otomatis (*fallback* pada HTTP `429` / `5xx`): `gemini-3.1-flash-lite` (`500 RPD` tambahan).
   - Parameter hemat token: `store: false` (stateless, tidak menyimpan riwayat), `thinking_level: "minimal"`, `max_output_tokens: 1024`, dan `resolution: "high"` (`1.120` token input per gambar; dapat diturunkan ke `"medium"` `560` token via konfigurasi).
   - Deduplikasi gambar berbasis hash **SHA-256** di Redis (`24 jam`) agar upload ulang foto yang sama menghabiskan **0 token & 0 RPD**.

---

## 2. Desain Backend (`C:\Armen\Java\Keuangan\src\main`)

### 2.1 Konfigurasi (`application.properties` & `GeminiProperties.java`)
Tambahkan properti berikut di `src/main/resources/application.properties` (tanpa nilai API key hardcoded; `GEMINI_API_KEY` disuplai lewat environment variable di VPS atau `kita-local.properties` di lokal yang sudah di-ignore Git):

```properties
# Multipart Upload (foto struk)
spring.servlet.multipart.max-file-size=5MB
spring.servlet.multipart.max-request-size=6MB

# Gemini Receipt Scanner
app.gemini.api-key=${GEMINI_API_KEY:}
app.gemini.base-url=${GEMINI_BASE_URL:https://generativelanguage.googleapis.com}
app.gemini.model=${GEMINI_MODEL:gemini-3.5-flash-lite}
app.gemini.fallback-model=${GEMINI_FALLBACK_MODEL:gemini-3.1-flash-lite}
app.gemini.media-resolution=${GEMINI_MEDIA_RESOLUTION:high}
app.gemini.timeout-ms=${GEMINI_TIMEOUT_MS:25000}
app.gemini.rate-limit-per-minute=${GEMINI_RATE_LIMIT_PER_MINUTE:10}
```

Buat `src/main/java/com/example/Keuangan/config/GeminiProperties.java` dengan `@Component` + `@ConfigurationProperties(prefix = "app.gemini")` untuk membungkus properti di atas secara *type-safe*.

### 2.2 Kontrak DTO (`src/main/java/com/example/Keuangan/dto/ReceiptScanResponse.java`)
```java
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
    public record ReceiptItem(
            String nama,
            BigDecimal qty,
            BigDecimal hargaSatuan,
            BigDecimal subtotal
    ) {}
}
```

### 2.3 Service Ekstraksi & Guardrails (`src/main/java/com/example/Keuangan/service/ReceiptScannerService.java`)
1. **Validasi File & Magic Bytes (Anti-Spoofing)**:
   - Pastikan `file != null && !file.isEmpty()` dan ukuran `<= 5 * 1024 * 1024` byte.
   - Periksa *magic bytes* header biner secara langsung (jangan hanya percaya `file.getContentType()`):
     - `image/jpeg`: diawali `FF D8 FF`
     - `image/png`: diawali `89 50 4E 47 0D 0A 1A 0A`
     - `image/webp`: byte `0..3` = `RIFF` dan byte `8..11` = `WEBP`
   - Tolak format lain dengan `ReceiptScanException(HttpStatus.BAD_REQUEST, "Format file harus berupa gambar JPG, PNG, atau WebP.")`.
2. **Cek Konfigurasi API Key**:
   - Jika `geminiProperties.getApiKey()` kosong/blank, lempar `ReceiptScanException(HttpStatus.SERVICE_UNAVAILABLE, "Fitur scan struk belum aktif (GEMINI_API_KEY belum dikonfigurasi).")`.
3. **Cache SHA-256 & Rate Limit Redis (Graceful Fallback jika Redis tidak aktif)**:
   - Hitung hash `SHA-256` dari `byte[]` gambar.
   - Cek key Redis `struk:cache:<userId>:<sha256>`: jika sudah ada JSON hasil scan sebelumnya, langsung kembalikan dengan `cached = true` (0 panggilan ke Gemini).
   - Cek counter Redis `struk:rl:<userId>` (`INCR` + `EXPIRE 60s`): jika `> rateLimitPerMinute` (default `10`/menit), lempar `ReceiptScanException(HttpStatus.TOO_MANY_REQUESTS, "Terlalu banyak pemindaian struk. Coba lagi dalam 1 menit.")`.
4. **Payload Resmi Gemini Interactions API (`POST {baseUrl}/v1/interactions`)**:
   - Header:
     - `x-goog-api-key: <apiKey>`
     - `Content-Type: application/json`
     - `Api-Revision: 2026-05-20`
   - Body JSON:
     ```json
     {
       "model": "gemini-3.5-flash-lite",
       "store": false,
       "system_instruction": "Anda adalah ekstraktor struk belanja dan bukti transaksi Indonesia. Baca gambar struk secara teliti, abaikan teks promosi, pastikan nominal dalam angka penuh Rupiah (contoh 18.500 ditulis 18500), format tanggal YYYY-MM-DD, dan pilih kategoriSaran yang paling cocok dari daftar kategori aktif yang diberikan.",
       "generation_config": {
         "thinking_level": "minimal",
         "max_output_tokens": 1024
       },
       "input": [
         {
           "type": "text",
           "text": "Ekstrak data struk ini. Daftar kategori PENGELUARAN aktif: [Makanan & Minuman, Gaya Hidup, Utilitas, Perawatan]. Daftar kategori PEMASUKAN aktif: [Gaji, Investasi]."
         },
         {
           "type": "image",
           "data": "<BASE64_IMAGE>",
           "mime_type": "image/jpeg",
           "resolution": "high"
         }
       ],
       "response_format": {
         "type": "text",
         "mime_type": "application/json",
         "schema": {
           "type": "object",
           "properties": {
             "isReceipt": { "type": "boolean" },
             "merchant": { "type": ["string", "null"] },
             "tanggal": { "type": ["string", "null"] },
             "jenis": { "type": "string", "enum": ["PENGELUARAN", "PEMASUKAN"] },
             "kategoriSaran": { "type": ["string", "null"] },
             "total": { "type": "number", "minimum": 0 },
             "pajak": { "type": ["number", "null"], "minimum": 0 },
             "diskon": { "type": ["number", "null"], "minimum": 0 },
             "metodePembayaran": { "type": ["string", "null"] },
             "items": {
               "type": "array",
               "items": {
                 "type": "object",
                 "properties": {
                   "nama": { "type": "string" },
                   "qty": { "type": "number" },
                   "hargaSatuan": { "type": ["number", "null"] },
                   "subtotal": { "type": "number" }
                 },
                 "required": ["nama", "qty", "subtotal"]
               }
             },
             "judulSaran": { "type": "string" }
           },
           "required": ["isReceipt", "jenis", "total", "items", "judulSaran"]
         }
       }
     }
     ```
   - **Fallback Model**: Jika request ke `model` mengembalikan HTTP `429` atau `5xx` dan `fallbackModel` berbeda serta tidak kosong, ulangi 1 kali menggunakan `fallbackModel` (`gemini-3.1-flash-lite`).
   - **Parsing Respons `v1/interactions`**: Ambil array `steps`, cari elemen `type == "model_output"` terakhir, gabungkan teks pada `content` bertipe `"text"`, lalu deserialisasi JSON menggunakan `ObjectMapper`.
5. **Post-Processing & Guardrails Output**:
   - Jika `!isReceipt`, lempar `ReceiptScanException(HttpStatus.UNPROCESSABLE_ENTITY, "Gambar tidak terdeteksi sebagai struk atau bukti transaksi.")`.
   - Jika `total <= 0` tetapi `items` memiliki subtotal positif, hitung `total = sum(items.subtotal) + coalesce(pajak, 0) - coalesce(diskon, 0)`. Jika tetap `<= 0`, lempar `422` (`"Nominal total struk tidak terbaca, silakan isi manual atau foto ulang lebih jelas."`).
   - Parse `tanggal` (`YYYY-MM-DD`); jika tidak valid atau `null`, gunakan `LocalDate.now()`.
   - Cocokkan `kategoriSaran` terhadap `KategoriService.list(jenis)` (*case-insensitive exact match* -> *contains match* -> *fallback* kategori aktif pertama pada `jenis` tersebut) sehingga `kategoriId` dan `kategori` selalu siap dipilih di UI.
   - Bentuk `deskripsiSaran` ringkas dari daftar `items` (contoh: `"2x Indomie Goreng (7.000), 1x Teh Botol (5.000) | Pembayaran: QRIS"`).
   - Simpan hasil valid ke cache Redis `struk:cache:<userId>:<sha256>` (TTL `24 jam`).

### 2.4 Controller & Penanganan Error
1. **`src/main/java/com/example/Keuangan/controller/ReceiptController.java`**:
   - `@RestController` `@RequestMapping("/api/v1/transaksi")`
   - `@PostMapping(value = "/scan-struk", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)`
   - Menerima `@RequestPart("file") MultipartFile file`, memanggil `receiptScannerService.scan(file)`, mengembalikan `ResponseEntity.ok(result)`.
   - Keamanan: `SecurityConfig.explicitApiCredential` sudah mengizinkan endpoint `/api/v1/**` dengan header `Authorization: Bearer <token>` melewati CSRF cookie check dan memvalidasi JWT via `JwtAuthenticationFilter`.
2. **`src/main/java/com/example/Keuangan/controller/GlobalExceptionHandler.java`**:
   - Tambahkan `@ExceptionHandler(ReceiptScannerService.ReceiptScanException.class)` yang mengembalikan `ResponseEntity.status(ex.getStatus()).body(Map.of("message", ex.getMessage()))`.
   - Tambahkan `@ExceptionHandler(MaxUploadSizeExceededException.class)` yang mengembalikan `413 Payload Too Large` dengan pesan `"Ukuran foto struk maksimal 5 MB."`.

---

## 3. Desain Frontend (`C:\Armen\Java\Keuangan\frontend\src`)

### 3.1 Kompresi Gambar di Browser (`frontend/src/utils/imageCompressor.ts`)
- Buat fungsi `compressReceiptImage(file: File): Promise<File>`:
  - Jika file bertipe `image/jpeg`, `image/png`, atau `image/webp` dan ukurannya `> 400 KB` (atau dimensi `> 1600px`), gambar di-render ke `<canvas>` dengan sisi terpanjang maks. `1600px` lalu diekspor sebagai `image/jpeg` (`quality = 0.82`).
  - Memangkas foto kamera HP dari `4-8 MB` menjadi `~200-450 KB` tanpa mengorbankan keterbacaan angka struk.

### 3.2 Tipe Data & API Client (`frontend/src/types/index.ts` & `frontend/src/services/api.ts`)
1. Tambahkan tipe `ReceiptItem` dan `ReceiptScanResponse` di `frontend/src/types/index.ts`.
2. Tambahkan method di `ApiService` (`frontend/src/services/api.ts`):
   ```ts
   async scanReceipt(file: File): Promise<ReceiptScanResponse> {
     const formData = new FormData();
     formData.append('file', file);
     const response = await this.client.post<ReceiptScanResponse>('/transaksi/scan-struk', formData, {
       headers: { 'Content-Type': 'multipart/form-data' },
       timeout: 30000,
     });
     return response.data;
   }
   ```
3. **Perbaikan Penyimpanan Deskripsi Item di `api.ts`**:
   - Saat ini `toBackendTransaction` hanya mengirim `deskripsi: data.title` sehingga `data.description` tidak ikut tersimpan.
   - Perbarui `toBackendTransaction` dan `fromBackendTransaction` dengan pemisah aman `"\n---\n"`:
     - Saat simpan: jika `data.description?.trim()` ada, kirim `deskripsi: `${data.title.trim()}\n---\n${data.description.trim()}``; jika kosong, kirim `data.title.trim()`.
     - Saat baca: jika `backendTx.deskripsi` memuat `"\n---\n"`, pecah bagian pertama menjadi `title` (agar tabel transaksi tetap rapi satu baris judul!) dan bagian kedua menjadi `description` (agar saat di-klik Edit, rincian item struk tetap terlihat lengkap). Transaksi lama tanpa `"\n---\n"` tetap kompatibel 100%.

### 3.3 UI Upload, Kamera & Preview-Edit (`TransactionForm.vue` & `Dashboard.vue`)
1. **`frontend/src/components/transactions/TransactionForm.vue`**:
   - Tambahkan prop opsional `autoTriggerScan?: boolean`.
   - Di bagian paling atas form (saat `!props.isEditing`), tampilkan kartu **"Scan Struk Otomatis (AI)"**:
     - Input file tersembunyi `accept="image/jpeg,image/png,image/webp"` (mendukung galeri & kamera HP) + area klik / *drag-and-drop*.
     - Saat file dipilih:
       1. Tampilkan thumbnail preview foto struk + spinner *"Memindai struk..."* (tombol Simpan dinonaktifkan sementara selama proses scan).
       2. Kompres gambar via `compressReceiptImage(file)` lalu panggil `api.scanReceipt(compressed)`.
       3. Isi otomatis state `form`:
          - `form.type = res.jenis`
          - `form.categoryId = res.kategoriId`
          - `form.title = res.judulSaran`
          - `form.amount = res.total`
          - `form.date = res.tanggal`
          - `form.description = res.deskripsiSaran`
       4. Tampilkan daftar ringkas `res.items` (nama item, qty, subtotal) dalam panel *collapsible* di bawah thumbnail struk sebagai acuan verifikasi pengguna, serta tombol **"Ganti foto"** jika ingin memindai ulang.
       5. Jika gagal (bukan struk / kuota habis / blur), tampilkan pesan error di kartu scan tanpa menghapus kemampuan pengguna mengisi form secara manual.
2. **`frontend/src/views/Dashboard.vue`**:
   - Tambahkan tombol **"Scan struk"** (ikon `CameraIcon` dari `@heroicons/vue/24/outline`) di samping tombol **"Tambah transaksi"** pada header Dompet Pribadi.
   - Saat diklik, buka modal `TransactionForm` dan langsung memicu pemilih foto struk (`autoTriggerScan = true`).

---

## 4. Daftar Lengkap File yang Akan Disentuh Saat Implementasi

### Backend
- `src/main/resources/application.properties` *(update konfigurasi multipart & `app.gemini.*`)*
- `src/main/java/com/example/Keuangan/config/GeminiProperties.java` *(baru)*
- `src/main/java/com/example/Keuangan/dto/ReceiptScanResponse.java` *(baru)*
- `src/main/java/com/example/Keuangan/service/ReceiptScannerService.java` *(baru)*
- `src/main/java/com/example/Keuangan/controller/ReceiptController.java` *(baru)*
- `src/main/java/com/example/Keuangan/controller/GlobalExceptionHandler.java` *(update handler `ReceiptScanException` & `MaxUploadSizeExceededException`)*
- `src/test/java/com/example/Keuangan/service/ReceiptScannerServiceTest.java` *(baru)*
- `src/test/java/com/example/Keuangan/controller/ReceiptControllerTest.java` *(baru)*

### Frontend
- `frontend/src/utils/imageCompressor.ts` *(baru)*
- `frontend/src/types/index.ts` *(update tipe `ReceiptItem` & `ReceiptScanResponse`)*
- `frontend/src/services/api.ts` *(update `scanReceipt` & pemisahan `title`/`description` pada `deskripsi`)*
- `frontend/src/components/transactions/TransactionForm.vue` *(update panel upload/preview struk & auto-fill form)*
- `frontend/src/views/Dashboard.vue` *(update tombol cepat `Scan struk`)*
- `frontend/tests/finance.spec.js` *(update E2E mock test scan struk -> preview/edit -> simpan)*

### Deployment / Docker (Saat Rilis ke VPS)
- Tambahkan `GEMINI_API_KEY=<key_ai_studio>` pada file `.env` di VPS (`keuangan-vps`) dan teruskan ke service backend di `docker-compose.yml` proyek `Keuangan`.

---

## 5. Rencana Pengujian & Kriteria Selesai (Quality Gate)
1. **Unit & Integration Test Backend (`.\mvnw.cmd test`)**:
   - Ekstraksi struk valid -> JSON `v1/interactions` ter-parse, kategori cocok, `200 OK`.
   - Penolakan file palsu (ekstensi `.jpg` tapi magic bytes teks/HTML) -> `400 Bad Request`.
   - Gambar bukan struk (`isReceipt: false`) -> `422 Unprocessable Entity`.
   - Simulasi HTTP `429` pada `gemini-3.5-flash-lite` -> otomatis *fallback* ke `gemini-3.1-flash-lite` dan sukses.
   - Simulasi upload foto struk identik ke-2 kali -> dilayani dari cache Redis (`cached: true`, 0 request tambahan ke Gemini).
   - `GEMINI_API_KEY` kosong -> `503 Service Unavailable` dengan pesan informatif.
   - Coverage JaCoCo pada kelas baru `>= 85%` agar Quality Gate SonarQube (`>= 80%`) tetap hijau.
2. **Build & E2E Test Frontend (`npm run build` & Playwright `finance.spec.js`)**:
   - Klik tombol **Scan struk** -> unggah sampel gambar PNG/JPEG -> pastikan `Judul`, `Jumlah (Rp)`, `Tanggal`, `Kategori`, dan `Deskripsi` terisi otomatis -> ubah nominal/judul -> klik **Simpan** -> pastikan transaksi muncul di `TransactionTable` dan rincian item tersimpan.

---

## 6. Pembaruan: Custom Prompt Filter Item Struk (Misal: "Ambil Menu Kopi Saja")

### 6.1 Tujuan
Memungkinkan pengguna memberi instruksi tambahan saat memindai struk (contoh: *"ambil menu salah satu kopi doang"* atau *"hitung makanan saja, abaikan minuman"*), sehingga Gemini hanya mengekstrak item yang diminta dan menghitung `total` khusus item tersebut.

### 6.2 Perubahan Backend
- **`ReceiptController.java`**:
  - Terima parameter opsional `@RequestParam(value = "prompt", required = false) String prompt` pada `POST /api/v1/transaksi/scan-struk`.
- **`ReceiptScannerService.java`**:
  - Overload `scan(MultipartFile file, @Nullable String customPrompt)` (dengan `scan(file)` tetap memanggil `scan(file, null)`).
  - Batasi panjang `customPrompt` maksimal `300` karakter.
  - Sisipkan hash `SHA-256` dari `customPrompt` ke key cache Redis (`struk:cache:<userId>:<imageHash>:<promptHash>`) agar hasil scan foto yang sama dengan prompt berbeda tidak saling menimpa.
  - Perbarui `SYSTEM_INSTRUCTION` dan `buildPrompt(...)` agar Gemini wajib memfilter array `items` serta menghitung `total` hanya dari item yang diminta pengguna.

### 6.3 Perubahan Frontend
- **`frontend/src/services/api.ts`**:
  - `scanReceipt(file: File, prompt?: string)` meneruskan field `prompt` ke `FormData` bila diisi.
- **`frontend/src/components/transactions/TransactionForm.vue`**:
  - Tambahkan kolom input opsional `#receipt-prompt` (*"Instruksi opsional, misal: ambil menu kopi saja"*) di dalam kartu **Scan struk otomatis**.
  - Simpan referensi file terakhir (`lastReceiptFile`) dan sediakan tombol **"Pindai ulang"** agar pengguna bisa mengubah instruksi prompt lalu memindai ulang struk yang sama tanpa memilih ulang file.
