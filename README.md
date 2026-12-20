# Dashboard Keuangan Pribadi

Vue 3, Spring Boot 4.0.11 (Java 25), PostgreSQL 16 dan Redis 7.

## Keamanan dan rilis

Lihat [panduan operasi](ops/README.md) sebelum push. CI memakai `frontend/`.
Untuk menjalankan Spring langsung, sediakan `DB_PASSWORD`, `DB_USERNAME`, `DB_URL` dan
`APP_JWT_SECRET` lewat environment proses. File `.env` dibaca oleh Compose.
Pratinjau H2 memakai konfigurasi tes terpisah.

## Pratinjau lokal Kita

Untuk mencoba fitur pasangan tanpa Docker, jalankan kelas `KitaPreview` di
`src/test/java/com/example/Keuangan` dari IDE dengan JDK 25 dan classpath tes.
Server hanya mendengarkan di `127.0.0.1:8092`. Database H2 dan daftar token
yang dicabut disimpan di memori dan dihapus saat server dihentikan.

Profil demo aktif di KitaPreview. Aplikasi biasa tidak mengisi transaksi contoh.
Untuk memeriksa frontend dari folder `frontend/` dengan Node.js 24 atau lebih baru,
jalankan `npm ci`, `npm test` dan `npm run build`.

Di PowerShell dari folder frontend, jalankan

```powershell
$env:VITE_API_BASE_URL='http://127.0.0.1:8092/api/v1'
npm run dev -- --host 127.0.0.1 --port 5175 --strictPort
```

Buka [Kita](http://localhost:5175/login). Daftarkan origin `http://localhost:5175`
di [Google OAuth Web Client](https://developers.google.com/identity/gsi/web/guides/get-google-api-clientid).
Isi `kita-local.properties` di direktori backend dan mulai ulang backend.

```properties
google.client-id=
kita.owner-email=
kita.partner-email=
kita.mail.enabled=false
kita.mail.invites=false
```

Gunakan dua alamat Gmail berbeda. Pada login Google pertama yang terverifikasi,
pemilik mendapat akun admin dengan ID lama. Pasangan dapat masuk langsung
tanpa undangan. Pratinjau selalu mematikan email. Jangan commit file konfigurasi.

## Email setelah deployment

Teruskan konfigurasi login ke proses backend melalui `GOOGLE_CLIENT_ID`,
`KITA_OWNER_EMAIL` dan `KITA_PARTNER_EMAIL`. Untuk email, siapkan `KITA_PUBLIC_URL`
berupa origin HTTPS publik serta `KITA_MAIL_CLIENT_ID`, `KITA_MAIL_CLIENT_SECRET`
dan `KITA_MAIL_REFRESH_TOKEN` dari [OAuth offline](https://developers.google.com/identity/protocols/oauth2/web-server)
dengan izin `https://www.googleapis.com/auth/gmail.send`. Simpan rahasia di server.

Setelah situs siap, `KITA_MAIL_ENABLED=true` mengaktifkan pemeriksaan setiap 15 menit
untuk kedua akun yang sudah tertaut. Laporan tanggal 1 WIB merangkum dompet bersama
bulan sebelumnya. Server harus aktif pada hari pengiriman. Undangan memerlukan
`KITA_MAIL_INVITES=true` juga dan hanya dikirim setelah konfirmasi manual pemilik.

## Menjalankan dengan Docker Compose

Gunakan Docker Desktop dengan Linux containers atau Docker Engine dengan Compose v2.
Docker membangun backend dan frontend dari kode sumber. Gunakan Compose v2.17+
atau versi lebih baru yang mendukung `additional_contexts`. Folder frontend bawaan
adalah `./frontend` relatif terhadap file Compose. Jika lokasinya
berbeda, isi `FRONTEND_DIR` di `.env` dengan jalur ke folder yang berisi `package-lock.json`.

Untuk salinan proyek baru tanpa file `.env`, jalankan di PowerShell dari folder proyek.
Perintah ini membuat konfigurasi lokal sekali saja.

```powershell
if (!(Test-Path .env)) {
    $db = [guid]::NewGuid().ToString('N')
    $jwt = [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')
    @("APP_PORT=8081", "POSTGRES_PASSWORD=$db", "APP_JWT_SECRET=$jwt") | Set-Content .env -Encoding ascii
}
```

Di sistem lain, salin `.env.example` ke `.env` dan ganti kedua nilai rahasia dengan nilai acak.
Simpan `.env` selama volume database digunakan. Mengubah POSTGRES_PASSWORD di file ini saja
tidak mengubah kata sandi PostgreSQL yang sudah diinisialisasi.

```sh
docker compose up -d --build --wait
docker compose ps
```

- [Finance Manager](http://127.0.0.1:5173/login) untuk masuk ke dashboard Vue.
  Nginx meneruskan `/api/` dan `/actuator/health` ke Spring Boot di jaringan Docker.
  Gunakan `FRONTEND_PORT` untuk mengganti port 5173. Setelah kode Vue berubah,
  jalankan `docker compose up -d --build --wait frontend`.
- [Swagger UI](http://127.0.0.1:8081/swagger-ui.html) untuk mencoba API.
- [Status aplikasi](http://127.0.0.1:8081/actuator/health) untuk memeriksa koneksi.
- Ganti APP_PORT di `.env` jika port 8081 terpakai, lalu jalankan kembali perintah di atas.
- Konfigurasi ini untuk pengembangan lokal. Login Google memerlukan konfigurasi backend di atas.

Flyway menjalankan migrasi dari `src/main/resources/db/migration` saat aplikasi mulai.
Untuk DBeaver atau pgAdmin di komputer ini, gunakan host `127.0.0.1`, port `5434`,
database dan pengguna `keuangan`, serta sandi `POSTGRES_PASSWORD` dari `.env`.
Port lokal dapat diubah lewat `POSTGRES_PORT` di `.env`. Backend tetap memakai
`postgres:5432`. Redis hanya tersedia di jaringan Compose pada `redis:6379`.
Volume `pg16_data` dan `redis_data` menyimpan data. Volume lama `postgres_data` tetap terpisah.

```sh
docker compose logs -f app
docker compose exec postgres psql -U keuangan -d keuangan
docker compose exec redis redis-cli ping
docker compose down
```

Gunakan `docker compose down` tanpa `-v` agar data tetap tersimpan.

## Endpoint

| Method | URL | Keterangan |
|---|---|---|
| GET | `/api/v1/kategori` | Semua kategori aktif |
| GET | `/api/v1/kategori?jenis=PEMASUKAN` | Gaji dan Investasi |
| GET | `/api/v1/kategori?jenis=PENGELUARAN` | Makanan & Minuman, Gaya Hidup, Utilitas dan Perawatan |
| GET | `/api/v1/kategori/{id}` | Detail kategori aktif |
| GET | `/api/v1/stats/ringkasan?bulan=2026-11` | Pemasukan, pengeluaran, selisih, total saldo |
| GET | `/api/v1/stats/kategori?bulan=2026-11` | Pengeluaran per kategori (GROUP BY) |
| GET | `/api/v1/stats/bulanan?jumlah=6` | Pemasukan vs pengeluaran per bulan |
| GET | `/api/v1/transaksi/terbaru` | 10 transaksi terakhir |
| POST | `/api/v1/transaksi` | Tambah transaksi (JSON) |
| PUT | `/api/v1/transaksi/{id}` | Perbarui transaksi |
| DELETE | `/api/v1/transaksi/{id}` | Hapus transaksi |

Gunakan JWT dari login sebagai `Authorization: Bearer <token>`. Ambil `kategoriId`
dari daftar kategori aktif sesuai jenis transaksi. Contoh untuk ID 3 pada instalasi baru

```json
{"tanggal":"2026-11-04","jenis":"PENGELUARAN","kategoriId":3,"deskripsi":"Makan siang","jumlah":35000}
```

Flyway V3–V5 menambahkan tabel kategori dan mengisi relasi tanpa menghapus nama
asli pada transaksi. Nama di luar daftar aktif tetap tersedia pada riwayat dan
statistik pemilik transaksi. Saat mengedit transaksi tersebut, pengguna dapat
mempertahankan kategori lama atau memilih kategori aktif yang sesuai.

## Struktur

```
src/main/java/com/example/Keuangan
  KeuanganApplication.java
  model/        Transaksi, JenisTransaksi
  repository/   TransaksiRepository (query agregasi JPQL)
  service/      StatistikService
  controller/   StatistikController, TransaksiController, HalamanController
  dto/          KategoriTotal
  config/       DataSeeder
src/main/resources
  application.properties
  templates/dashboard.html
```

## Pindah ke React / Vue

Backend tidak perlu diubah: front end baru cukup memanggil endpoint `/api/...` di atas.
Jika front end berjalan di port lain (mis. Vite di 5173), tambahkan konfigurasi CORS di Spring Boot.

## Ide pengembangan

- Anggaran (budget) per kategori dan peringatan jika terlampaui
- Filter rentang tanggal dan pencarian transaksi
- Login (Spring Security) agar tiap pengguna punya data sendiri
- Ekspor ke CSV/Excel
