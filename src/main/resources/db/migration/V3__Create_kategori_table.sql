CREATE TABLE kategori (
    id BIGSERIAL PRIMARY KEY,
    nama VARCHAR(100) NOT NULL,
    jenis VARCHAR(20) NOT NULL CHECK (jenis IN ('PEMASUKAN', 'PENGELUARAN')),
    icon VARCHAR(50) NOT NULL,
    warna VARCHAR(7) NOT NULL CHECK (warna ~ '^#[0-9A-Fa-f]{6}$'),
    aktif BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (id, jenis)
);
CREATE UNIQUE INDEX kategori_jenis_nama ON kategori (jenis, lower(btrim(nama)));
