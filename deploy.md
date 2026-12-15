# Rencana deployment Keuangan Kita

**Implementasi lokal tersedia.** Ikuti [panduan operasional](ops/README.md) untuk konfigurasi terkini. Daftar berikut merupakan rencana awal. Targetnya satu rilis untuk frontend Vue dan backend Spring Boot di VPS. Rilis pertama menampilkan halaman login melalui HTTPS dengan OAuth dan semua email masih mati. Login Google diaktifkan sesudah domain teruji. Undangan tetap memerlukan keputusan terpisah dari pemilik.

| Tahap | Pemicu | Syarat untuk lanjut |
| --- | --- | --- |
| Pemeriksaan | Pull request ke `main` | Tes, build, SonarQube Cloud dan Snyk lulus |
| Publikasi | Push hasil merge ke `main` | Periksa ulang commit hasil merge, pindai kedua image, lalu terbitkan ke GHCR |
| Deployment | Pemilik menjalankan `workflow_dispatch` dari `main` | Sepasang digest dari satu rilis terverifikasi, akses VPS siap, cadangan tersedia |
| Aktivasi | Pemilik mengonfigurasi domain di Google | Kedua akun terverifikasi, akun lain ditolak, pengiriman email tetap mati |

## 1. Amankan push pertama

Remote [armandaniswara/keuangan-deployment](https://github.com/armandaniswara/keuangan-deployment) sudah memiliki [workflow lama](.github/workflows/ci-cd.yml). **Jangan langsung push ke `main`.** Workflow lama mencoba deploy setiap push ke `main`, hanya menerbitkan image backend, menarik `latest` dan menghentikan stack. [Compose lokal](docker-compose.yml) masih membangun dari source sehingga image yang ditarik belum tentu dipakai.

- [ ] Cek visibilitas repo dan paket GHCR. Gunakan akses privat untuk aplikasi ini. Pastikan tidak ada data keuangan, alamat pribadi atau kredensial yang ikut terkirim ke GitHub atau layanan analisis.
- [ ] Buat branch `codex/deploy-pipeline` dari `main` yang sudah diperiksa. Tinjau perubahan lokal yang belum di-commit dan pisahkan perubahan fitur dari pipeline.
- [ ] Hapus nilai tetap `spring.datasource.password` dan `app.jwt.secret` dari [application.properties](src/main/resources/application.properties). Wajibkan nilai runtime untuk produksi. Ganti setiap kunci yang pernah masuk riwayat Git dan masih dipakai. Untuk volume PostgreSQL lama, koordinasikan perubahan sandi role dengan konfigurasi aplikasi.
- [ ] `app.log` dan `test.json` sudah dilacak Git. Tinjau keduanya, hentikan pelacakan log tanpa menghapus salinan lokal, dan pertahankan hanya fixture sintetis. Abaikan log, dump, kunci SSH dan file `.env` di semua subfolder kecuali templat tanpa nilai rahasia. Periksa riwayat dan hasil pemindaian secret sebelum push.
- [ ] Frontend saat ini di `C:\Armen\Tampilaln\finance-app` belum memiliki repo Git. Usulan awal memakai satu repo agar kedua layanan selalu berasal dari commit yang sama. Salin source ke `frontend/` beserta lockfile, konfigurasi dan aset yang diperlukan. Pertahankan folder asli. Kecualikan `.env`, `node_modules`, `dist` dan konfigurasi IDE. Set `FRONTEND_DIR=./frontend` untuk build Compose dari checkout baru.
- [ ] Ganti workflow lama dalam PR pertama. Gunakan tiga job berurutan di `.github/workflows/ci-cd.yml` dengan persetujuan manual untuk deployment dari main. Hapus pemicu deploy lama sebelum memasang akses VPS. Pastikan tidak ada workflow lama lain yang bisa mengakses kunci produksi.
- [ ] Tinjau `git diff --cached --stat` dan `git diff --cached` secara lokal. Setelah bersih, push hanya branch dengan `git push -u origin codex/deploy-pipeline`. Buka PR ke `main` dan wajibkan pemeriksaan sebelum merge jika fitur proteksi branch tersedia.

## 2. Siapkan kredensial

Masukkan nilai langsung di [GitHub Actions secrets](https://github.com/armandaniswara/keuangan-deployment/settings/secrets/actions) atau [environment production](https://github.com/armandaniswara/keuangan-deployment/settings/environments). Jangan kirim nilainya lewat chat, commit, input manual workflow, log atau artefak. Berikan setiap secret hanya ke langkah yang membutuhkannya.

| Nama | Lokasi | Cara menyiapkan |
| --- | --- | --- |
| `SONAR_TOKEN` | Actions secret | Impor repo ke SonarQube Cloud, pilih analisis GitHub Actions, buat token analisis dengan akses minimum di akun Sonar. Matikan analisis otomatis yang tumpang tindih. |
| `SONAR_ORGANIZATION`, `SONAR_PROJECT_KEY` | Actions variables | Salin identifier organisasi dan proyek dari SonarQube Cloud. |
| `SNYK_TOKEN` | Actions secret | Gunakan token akun layanan Snyk bila tersedia atau token pribadi untuk organisasi proyek. |
| `SONAR_HOST_URL` | Actions secret | URL server Sonar, misalnya `https://sonarcloud.io`. |
| `SNYK_ORG` | Actions variable opsional | Jika kosong, gunakan organisasi default Snyk. |
| `VPS_SSH_KEY` | Secret environment `production` | Buat pasangan kunci Ed25519 khusus deploy. Pasang public key di akun deploy VPS, simpan private key sebagai secret ini. |
| `VPS_HOST`, `VPS_PORT`, `VPS_USER` | Secrets environment `production` | Host, port SSH dan pengguna deploy. |
| `VPS_APP_DIR` | Actions variable | Direktori absolut instalasi Keuangan, misalnya `/opt/keuangan`. |
| `VPS_KNOWN_HOSTS` | Environment `production` | Simpan entri host SSH yang diverifikasi melalui konsol penyedia VPS. Wajibkan pemeriksaan host key saat koneksi. |
| `GITHUB_TOKEN` | Otomatis dari Actions | Beri `packages: write` hanya ke job publikasi. Job deploy cukup membaca paket dan metadata rilis. |
| `GHCR_TOKEN` | Opsional, hanya di VPS | Utamakan token job sementara untuk pull melalui stdin. Jika perlu akses pull mandiri, gunakan PAT classic khusus baca paket dengan `read:packages`, batasi akses paket dan simpan di credential store VPS. |

Koneksi saat ini memakai SSH. Token API penyedia VPS tidak diperlukan untuk menjalankan Compose. Batasi kunci SSH ke skrip rilis yang dikelola root dengan argumen tervalidasi. Jangan beri akun deploy akses shell root atau akses Docker tanpa batas.

Batasi environment ke branch `main` dan gunakan persetujuan bila paket GitHub mendukungnya. Jika environment terlindung tidak tersedia, pisahkan akses deploy ke repo privat khusus rilis yang hanya dikelola pemilik. Jangan berikan kunci VPS ke workflow PR. Rotasi dan cabut token lama saat berganti pengelola atau ada dugaan kebocoran.

## 3. CI dan pemeriksaan keamanan

Gunakan runner Linux bersih dengan Java 25, Node.js 24 dan versi alat yang dikunci. Pin GitHub Actions eksternal ke SHA penuh. Hak akses awal `contents: read`. Jangan menjalankan kode PR yang tidak dipercaya dengan token. Pada PR dari fork, jalankan tes tanpa secret dan wajibkan pemeriksaan lengkap atas commit yang sudah ditinjau sebelum rilis.

1. **Tes aplikasi.** Jalankan `chmod +x mvnw` dan `./mvnw -B -ntp clean verify`. Di `frontend/` jalankan `npm ci` dan `npm run build` agar pemeriksaan TypeScript ikut berjalan. Tes unit memakai H2. Tambahkan uji migrasi Flyway dan startup dengan PostgreSQL 16 dan Redis 7 sementara, terpisah dari data asli.
2. **SonarQube Cloud.** Gunakan scanner dari root dengan `sonar.sources=src/main/java,frontend/src`, `sonar.tests=src/test/java`, `sonar.java.binaries=target/classes`, organisasi dan project key di atas. Gunakan checkout riwayat penuh. Set `sonar.qualitygate.wait=true`. Usulan Quality Gate mewajibkan temuan keamanan baru diselesaikan dan hotspot baru ditinjau. Tambahkan JaCoCo dan laporan LCOV saat tes frontend tersedia sebelum menerapkan ambang cakupan.
3. **Snyk Open Source.** Dari root jalankan `snyk test --file=pom.xml --severity-threshold=high` dan di `frontend/` jalankan `snyk test --file=package.json --severity-threshold=high` dengan lockfile hasil checkout. Tambahkan `--org` hanya jika `SNYK_ORG` tersedia.
4. **Build dan Snyk Container.** Bangun sekali di job yang memindai dan memublikasikan image. Backend menggunakan [Dockerfile](Dockerfile). Frontend menggunakan [Dockerfile Nginx](docker/frontend/Dockerfile) dengan konteks `docker/frontend` dan Buildx `--build-context finance=./frontend`. Muat kedua image ke runner, lalu jalankan `snyk container test <image:sha> --severity-threshold=high` untuk masing-masing. Periksa juga image PostgreSQL dan Redis yang dipilih sebelum rilis.
5. **Keputusan rilis.** Hentikan publikasi jika tes gagal, Quality Gate gagal atau timeout, ada temuan High/Critical Snyk, token wajib kosong, atau pemindaian gagal dijalankan. Jangan gunakan `continue-on-error` untuk langkah wajib. Pastikan paket Sonar dan Snyk mendukung repo privat dan analisis yang dipilih sebelum mengaktifkan gate.
6. **Publikasi.** Hanya push ke `main` yang lulus semua pemeriksaan boleh menerbitkan image yang sama ke `ghcr.io/armandaniswara/keuangan-deployment/app:<sha>` dan `ghcr.io/armandaniswara/keuangan-deployment/frontend:<sha>`. Simpan SHA Git, kedua digest, versi Compose produksi dan hasil pemeriksaan dalam satu manifest rilis tanpa secret. Jika publikasi parsial, jangan buat manifest siap deploy.

## 4. Persiapan VPS dan data

- [ ] Pasang Docker Engine, Compose v2 dan reverse proxy HTTPS di host. Arahkan DNS domain ke VPS. Publikasikan hanya HTTP untuk redirect/validasi sertifikat dan HTTPS. Batasi SSH ke jalur administrasi dan runner yang disetujui.
- [ ] Siapkan `compose.prod.yml` terpisah. Gunakan `image:` dengan digest hasil CI dan tanpa `build:`. Pertahankan nama layanan `frontend`, `app`, `postgres`, `redis`, healthcheck, volume persisten dan project Compose yang konsisten. Kunci versi PostgreSQL 16 dan Redis 7 ke digest yang diuji.
- [ ] Reverse proxy meneruskan ke `127.0.0.1:5173`. Nginx frontend meneruskan `/api/` ke `app:8080`. Aplikasi memakai `postgres:5432` dan `redis:6379` di jaringan internal. Jangan publikasikan database, Redis, backend, Swagger atau Actuator. Port host PostgreSQL `5434` hanya untuk pengembangan lokal. Batasi CORS ke origin produksi.
- [ ] Simpan `POSTGRES_PASSWORD`, `APP_JWT_SECRET`, `KITA_OWNER_EMAIL` dan `KITA_PARTNER_EMAIL` di file runtime VPS dengan izin terbatas. Teruskan eksplisit ke container, termasuk pemetaan `POSTGRES_PASSWORD` ke `SPRING_DATASOURCE_PASSWORD`. Gunakan kunci JWT acak khusus produksi. Aktifkan `SPRING_FLYWAY_ENABLED=true`. Jangan salin `kita-local.properties` atau rahasia ke image.
- [ ] Rilis pertama memakai `GOOGLE_CLIENT_ID` kosong, `KITA_MAIL_ENABLED=false` dan `KITA_MAIL_INVITES=false`. Jangan pasang kredensial Gmail. Pastikan template Compose tidak mewajibkan OAuth untuk startup.
- [ ] Tentukan sumber data sebelum migrasi. Pratinjau H2 berada di memori dan terpisah dari PostgreSQL lokal. Jangan menghentikannya jika masih ada data yang perlu diselamatkan. Untuk migrasi PostgreSQL, buat `pg_dump -Fc`, enkripsi, salin melalui jalur privat dan uji pemulihan di database kosong terisolasi. Cocokkan ID admin, jumlah transaksi, total pemasukan/pengeluaran dan isi dompet bersama. Jangan timpa database yang sudah berisi data.

## 5. Rilis pertama dan pemulihan

1. Jalankan deploy manual untuk SHA yang sudah lulus di `main`. Pastikan run CI berasal dari repo dan workflow tepercaya, SHA cocok dengan manifest, dan kedua digest tersedia. Kunci satu deployment per waktu dengan `concurrency` dan jangan batalkan migrasi yang sedang berjalan.
2. Catat manifest aktif dan nama volume. Cek kapasitas disk, validasi Compose dengan `config --quiet` dan jalankan `pull` sebelum mengganti layanan. Jika ada database lama, hentikan sementara penulisan, ambil cadangan final dan pastikan bisa dipulihkan. Untuk database baru gunakan hasil restore yang sudah diuji atau inisialisasi kosong yang disetujui.
3. Dari direktori rilis jalankan `docker compose --env-file .env -f compose.prod.yml -p keuangan up -d --no-build --wait` setelah memastikan nama project cocok dengan volume tujuan. Hindari `down -v`, penghapusan volume, dan pembersihan image sebelum verifikasi selesai.
4. Periksa status semua container, riwayat Flyway termasuk V7 dan health backend dari jaringan internal. Dari domain HTTPS, pastikan `/login` tampil, `/api/v1/auth/google/config` mengembalikan Client ID kosong, login lama dan akses tanpa autentikasi ke data ditolak. Pastikan tombol undangan tersembunyi tanpa mencoba mengirim email.
5. Bila pemeriksaan gagal, hentikan aktivasi. Kembalikan dua digest dan Compose rilis sebelumnya hanya jika skema masih kompatibel. Jika migrasi tidak kompatibel, pertahankan mode pemeliharaan dan pulihkan cadangan ke database terpisah. Verifikasi data serta rekonsiliasi tulisan baru sebelum beralih. Pada rilis perdana yang gagal, pertahankan data sumber dan tutup akses publik.

## 6. Sesudah HTTPS terverifikasi

- [ ] Daftarkan origin HTTPS di OAuth Client tipe Web. Pasang `GOOGLE_CLIENT_ID` di VPS dan perbarui layanan backend. Akun pemilik harus tetap terhubung ke ID admin lama. Periksa akses dompet pribadi dan bersama dengan data uji. Pasangan yang diizinkan dapat masuk tanpa email undangan.
- [ ] Uji penolakan akun ketiga dan pastikan login sandi serta pendaftaran publik tetap terkunci. Jangan aktifkan Gmail sebagai bagian dari deployment atau login.
- [ ] Setelah ada persetujuan terpisah, konfigurasi Gmail untuk notifikasi dan laporan. Pertahankan `KITA_MAIL_INVITES=false` sampai pemilik ingin mengundang. Pengiriman undangan tetap harus dikonfirmasi dari aplikasi.

## Referensi

- [GitHub Actions secrets](https://docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/use-secrets), [environment produksi](https://docs.github.com/en/actions/how-tos/deploy/configure-and-manage-deployments/manage-environments) dan [GHCR](https://docs.github.com/en/packages/working-with-a-github-packages-registry/working-with-the-container-registry)
- [SonarQube Cloud untuk GitHub Actions](https://docs.sonarsource.com/sonarqube-cloud/advanced-setup/ci-based-analysis/github-actions-for-sonarcloud) dan [parameter Quality Gate](https://docs.sonarsource.com/sonarqube-cloud/analyzing-source-code/analysis-parameters/parameters-not-settable-in-ui)
- [Autentikasi Snyk CLI](https://docs.snyk.io/snyk-cli/authenticate-to-use-the-cli), [pemeriksaan dependensi](https://docs.snyk.io/snyk-cli/commands/test) dan [pemeriksaan image](https://docs.snyk.io/snyk-cli/commands/container-test)
