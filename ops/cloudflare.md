# Cloudflare Tunnel untuk Keuangan

Gunakan konektor di host VPS Linux dengan systemd. Permintaan HTTPS diteruskan ke Nginx frontend di `http://127.0.0.1:5173`. Nginx meneruskan `/api/` ke Spring Boot di jaringan privat Compose. PostgreSQL dan Redis tetap internal.

1. Di Cloudflare pilih **Networking → Tunnels → Create a tunnel**. Beri nama `keuangan-kita`. Ganti example.com dengan zona Cloudflare milikmu. Gunakan subdomain `kita` pada zona `example.com`. Isi `KITA_PUBLIC_URL=https://kita.example.com` di .env VPS tanpa garis miring akhir. Biarkan GOOGLE_CLIENT_ID kosong untuk rilis pertama.
2. Ikuti [panduan tunnel terkelola](https://developers.cloudflare.com/cloudflare-one/networks/connectors/cloudflare-tunnel/get-started/create-remote-tunnel/) untuk membuat tunnel khusus Keuangan. Instal paket resmi cloudflared yang mendukung [--token-file](https://developers.cloudflare.com/cloudflare-one/networks/connectors/cloudflare-tunnel/configure-tunnels/run-parameters/#token-file) dan pastikan executable berada di /usr/bin/cloudflared. Unit ini dipasang terpisah dari konektor aplikasi lain.
3. Sebagai root di VPS, simpan hanya token tunnel lewat input tersembunyi Bash. Jangan salin perintah lengkap dari dashboard atau menaruh token di GitHub, frontend, atau riwayat shell.

```bash
install -d -m 0700 /etc/keuangan
umask 077
read -rs -p 'Tunnel token > ' token
printf '\n'
[[ -n "$token" ]] && printf '%s' "$token" > /etc/keuangan/tunnel-token
unset token
install -m 0644 ops/keuangan-tunnel.service /etc/systemd/system/
systemctl daemon-reload
systemctl enable --now keuangan-tunnel.service
systemctl is-active keuangan-tunnel.service
```

4. Tunggu rilis Keuangan lulus pemeriksaan CI dan healthcheck. Cek respons lokal sebelum menambahkan rute publik.

```bash
curl -fsS http://127.0.0.1:5173/login >/dev/null
curl -fsS http://127.0.0.1:5173/api/v1/auth/google/config | jq -e '.clientId == ""'
```

5. Setelah konektor Healthy, tambahkan satu Published application route untuk hostname pilihan, tipe HTTP, service URL `127.0.0.1:5173`. Pastikan HTTPS aktif dan cache dilewati untuk /api/*. Jangan arahkan hostname ke port database atau API langsung. Tidak perlu membuka port masuk HTTP/HTTPS atau memasang Caddy untuk aplikasi ini. Pertahankan akses SSH khusus deployment.
6. Uji /login dan /api/v1/auth/google/config dari domain HTTPS. Pastikan akses anonim ke /api/v1/auth/me ditolak. Setelah itu saja daftarkan origin Google OAuth dan aktifkan Client ID. Gmail dan undangan tetap mati.

Untuk menghentikan akses, nonaktifkan rute khusus Keuangan dan jalankan `systemctl stop keuangan-tunnel.service`. Data dan volume Compose tetap tersedia.
