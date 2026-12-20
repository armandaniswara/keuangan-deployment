ALTER TABLE cerita ADD COLUMN kategori_id BIGINT REFERENCES kategori(id);
ALTER TABLE cerita ADD COLUMN kategori VARCHAR(100);
ALTER TABLE cerita ADD COLUMN sumber_transaksi_id BIGINT REFERENCES transaksi(id) ON DELETE SET NULL;
