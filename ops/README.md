# Operasi Keuangan Kita

Semua perubahan disiapkan lokal. GitHub dan VPS baru memakai aturan ini setelah workflow baru masuk ke repo dan konfigurasi eksternal selesai. Hindari push langsung ke main karena salinan workflow lama di GitHub masih mencoba deploy otomatis.

## Sebelum membuka PR

1. Perlakukan sandi database dan kunci JWT lama sebagai bocor. Telusuri penggunaan keduanya, cabut atau rotasi di semua lingkungan terdampak, periksa log akses dan cabut sesi lama. Mengubah file konfigurasi saja tidak memperbarui sandi role PostgreSQL. Jangan menimpa volume. Hindari menaruh nilai rahasia dalam perintah yang disimpan riwayat shell.
2. Pasang Gitleaks 8.30.1 di PATH. Aktifkan hook dengan `git config --local core.hooksPath .githooks` setelah meninjau skrip. Untuk checkout Linux pastikan `chmod +x .githooks/pre-commit`. Hook memeriksa staging. Untuk audit riwayat jalankan `gitleaks git --redact=100 --log-opts="--all" .`. Tindak lanjuti dua nilai historis di properti Spring dan penggunaan ulang sandi di Compose. CI memeriksa file sekarang dan rentang commit baru.
3. Gunakan `frontend/` untuk perubahan yang akan dirilis. Salinan awal berasal dari folder finance-app eksternal. Keduanya tidak tersinkron otomatis. Compose memakai `./frontend` secara default. Untuk salinan lama, gunakan `FRONTEND_DIR=../../Tampilaln/finance-app` di .env.
4. Tinjau file baru, hasil tes dan diff pada branch terpisah. Jangan commit kredensial asli, data keuangan atau cadangan. Aktifkan MFA, repo dan paket privat, push protection bila tersedia, proteksi main dan review perubahan workflow. Pastikan secret deploy lama tidak tersedia untuk PR.
5. Branch `codex/security-hardening` menjalankan CI tanpa publikasi. Di GitHub Actions buat secrets `SONAR_TOKEN`, `SONAR_HOST_URL`, `SNYK_TOKEN` dan variables `SONAR_ORGANIZATION`, `SONAR_PROJECT_KEY`. Untuk SonarQube Cloud gunakan `https://sonarcloud.io` dan project key khusus Keuangan. Variable `SNYK_ORG` opsional. Jika kosong, Snyk menggunakan organisasi default akun. Konfigurasikan Quality Gate di SonarQube Cloud, nonaktifkan analisis otomatis yang tumpang tindih. Pastikan izin pengiriman kode dan metadata ke layanan analisis. Wajibkan job verify dan images. PR dari fork dan Dependabot perlu ditinjau ulang di branch internal tepercaya, tanpa memberikan secret pada kode eksternal.
6. Merge yang lulus akan memublikasikan dua image GHCR dan satu artefak release. Publikasi tidak mengakses server. Tahap Deploy to VPS dilewati pada push biasa.

## Persiapan sekali di VPS Linux

- Instal Docker Compose v2 dengan dukungan beberapa --env-file, Bash, jq, curl, flock dan age. Target server Linux x86-64. Gunakan [Cloudflare Tunnel](cloudflare.md) di host untuk akses HTTPS, pertahankan port aplikasi di loopback dan batasi SSH. Caddy tidak diperlukan untuk tunnel.
- Isi Actions variable `VPS_APP_DIR` dengan direktori absolut khusus Keuangan, misalnya `/opt/keuangan`, milik root dengan mode 0700. Sesuaikan semua contoh jalur di bawah. Hindari tanda tilde, symlink dan garis miring di akhir. Pasang versi terbaru kedua skrip di folder ops sebelum memakai workflow baru. Skrip rilis memeriksa kecocokan direktori dengan lokasi instalasi. Salin `compose.prod.yml` dari commit yang disetujui tanpa konversi CRLF, serta folder ops. Bandingkan jika ada perubahan sebelum rilis. Release memeriksa checksum Compose. Direktori kerja tidak boleh dapat ditulis akun SSH.
- Simpan .env mode 0600 di direktori itu. Isi POSTGRES_PASSWORD, APP_JWT_SECRET (acak, minimal 32 karakter), KITA_PUBLIC_URL (origin HTTPS tanpa slash akhir), KITA_OWNER_EMAIL dan KITA_PARTNER_EMAIL (dua alamat Gmail yang berbeda). Awalnya kosongkan GOOGLE_CLIENT_ID. Email dan undangan dimatikan secara eksplisit di Compose produksi.
- Autentikasikan Docker root di GHCR dengan akun terbatas baca paket melalui credential store. Simpan public recipient age di recipients.txt dan kunci privat pemulihan secara terpisah di luar VPS.
- Gunakan akun SSH deploy tanpa akses grup Docker. Batasi public key melalui authorized_keys dengan `restrict,command="sudo -n /opt/keuangan/ops/release.sh"`. Beri sudo hanya untuk skrip root itu tanpa argumen. Pastikan skrip executable. Verifikasi host key melalui konsol VPS.
- Buat environment production di GitHub khusus main dengan persetujuan bila tersedia. Isi VPS_HOST, VPS_PORT, VPS_USER, VPS_SSH_KEY dan VPS_KNOWN_HOSTS. Untuk port nonstandar gunakan format [host]:port pada known_hosts. Gunakan VPS_APP_DIR di Variables untuk direktori aplikasi. Jangan pasang kredensial di repo jika proteksi environment belum memadai.
- Project Compose bernama keuangan. Periksa volume aktual sebelum pertama kali menjalankan. Cadangkan sumber, uji restore di tempat terisolasi dan cocokkan total serta kepemilikan data. Jika memindahkan data lokal, siapkan pemulihan PostgreSQL ke volume tujuan terlebih dahulu. Rilis tidak menyalin database dari komputer. Buat file kosong first-release-approved di direktori tersebut hanya setelah langkah ini disetujui.

## Rilis, cadangan dan pemulihan

Pilih **Actions → Keuangan CI/CD → Run workflow** pada main dan centang konfirmasi deployment. Ketiga tahap berjalan berurutan. Tahap terakhir hanya menerima artefak dari run yang sama dan memeriksa ulang SHA main. Skrip menarik empat image sesuai digest, mencadangkan database aktif pada rilis lanjutan dan menunggu healthcheck. Pastikan halaman login di domain HTTPS tampil, identitas Google masih kosong, serta API privat terkunci. OAuth dapat diaktifkan secara terpisah sesudahnya dengan mengisi GOOGLE_CLIENT_ID dan menerapkan ulang rilis. Token lama tanpa penanda tujuan wajib diganti dengan login ulang.

Jadwalkan backup harian melalui cron root di VPS setelah active.env terbentuk. Contoh pukul 02.15 sesuai zona waktu server.

```cron
15 2 * * * flock -n /opt/keuangan/.release.lock /bin/bash /opt/keuangan/ops/backup.sh
```

Pantau kegagalan cron dan ruang disk, salin berkas terenkripsi ke penyimpanan lain dan uji dekripsi serta pg_restore ke database terisolasi. Backup hanya mencakup PostgreSQL. Simpan konfigurasi dan kunci terpisah.

Jika rilis gagal, hentikan trafik sebelum penanganan. active.env tetap berisi rilis sukses terakhir selama pemeriksaan belum lulus. Sesudah rilis sukses, previous.env memuat versi sebelumnya. Pulihkan juga file Compose yang cocok. Hanya bila skema kompatibel, jalankan dari direktori produksi dengan manifest pilihan, misalnya untuk rilis gagal sebelum pergantian active.env.

```sh
docker compose -p keuangan --env-file .env --env-file active.env -f compose.prod.yml up -d --no-build --wait
```

Jika skema tidak kompatibel, pulihkan cadangan di database terpisah dan rekonsiliasi transaksi baru sebelum mengalihkan trafik. Jangan hapus volume atau menimpa database sumber.
