CREATE TABLE transaksi (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    tanggal DATE NOT NULL,
    jenis VARCHAR(20) NOT NULL CHECK (jenis IN ('PEMASUKAN', 'PENGELUARAN')),
    kategori VARCHAR(100) NOT NULL,
    deskripsi TEXT,
    jumlah DECIMAL(19,2) NOT NULL CHECK (jumlah > 0),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_transaksi_user
        FOREIGN KEY (user_id) REFERENCES users(id)
        ON DELETE CASCADE
);

CREATE INDEX idx_transaksi_user_id ON transaksi(user_id);
CREATE INDEX idx_transaksi_user_tanggal ON transaksi(user_id, tanggal);