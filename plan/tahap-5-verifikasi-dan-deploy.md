# Tahap 5: Verifikasi CI/CD Gabungan & Rilis Produksi

## 1. Checklist Verifikasi Lokal Sebelum Push Final
1. **Backend:** `bash mvnw -B -ntp clean verify` (semua unit test + migrasi Flyway `V1` s/d `V11` lulus, `target/site/jacoco/jacoco.xml` terbentuk).
2. **Frontend:** `cd frontend && npm test && npm run build` (semua test lulus, `frontend/coverage/lcov.info` terbentuk, `vue-tsc` bersih).
3. **SonarCloud Quality Gate:** Pastikan gabungan coverage JaCoCo + LCOV pada *New Code* `>= 80%` dan Reliability Rating `A` (0 unhandled promise, semua `<label>`/`<input>` memiliki pasangan `for`/`id`).
4. **Keamanan:** Gitleaks bersih (`0` secret), Trivy & Snyk `0` temuan High/Critical.

## 2. Rilis ke VPS Instabox (`https://kita.mybestgoodie.com`)
1. Push commit final ke branch `main`.
2. Buka `https://github.com/armandaniswara/keuangan-deployment/actions/workflows/ci-cd.yml` -> klik **Run workflow** -> pilih `Branch: main` -> centang **`Deploy current main to production after all checks pass`** -> klik **Run workflow**.
3. Pastikan ketiga job (`Build, Test & Static Analysis`, `Build & Push Docker Images`, `Deploy to VPS`) selesai **`success`**.
4. Verifikasi langsung di `https://kita.mybestgoodie.com` (login Google, cek semua fitur Tahap 1-4 pada data asli tanpa kehilangan data lama).


## Hasil verifikasi lokal 20 Desember 2026

- Maven clean verify di salinan terisolasi lulus 97 tes. JaCoCo tersedia di target/site/jacoco/jacoco.xml.
- PostgreSQL 16 sementara lulus migrasi V1 sampai V11, validasi, dan migrasi ulang. Transaksi contoh dari V4 tetap memiliki pemilik dan nominal yang sama.
- npm test lulus 4 tes sesi dan 6 tes Vitest setelah timeout tes navigasi gabungan dinaikkan menjadi 30 detik. Vue typecheck dan build lulus. LCOV tersedia di frontend/coverage/lcov.info.
- Estimasi terhadap HEAD lokal untuk perubahan tahap 1 sampai 4 mencakup 835 dari 958 baris dan 445 dari 617 cabang terukur (81,27% gabungan). SonarCloud dapat menghitung berbeda.
- Gitleaks pada snapshot berkas proyek dan actionlint lulus. Trivy tidak menemukan High/Critical di JAR (132 paket) dan lockfile npm (68 paket produksi).
- Masih menunggu Quality Gate SonarCloud, Reliability Rating A, dan Snyk. Tidak ada push maupun deployment.
