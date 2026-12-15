ALTER TABLE transaksi ADD COLUMN kategori_id BIGINT;

-- Keep original text intact. Unrecognised labels stay out of the shared catalogue.
INSERT INTO kategori (jenis, nama, icon, warna, aktif)
SELECT jenis, min(kategori), 'tag', '#68758B', false
FROM transaksi
GROUP BY jenis, lower(btrim(kategori))
ON CONFLICT DO NOTHING;

UPDATE transaksi t SET kategori_id = k.id
FROM kategori k
WHERE k.jenis = t.jenis AND lower(btrim(k.nama)) = lower(btrim(t.kategori));

ALTER TABLE transaksi
    ALTER COLUMN kategori_id SET NOT NULL,
    ADD CONSTRAINT fk_transaksi_kategori FOREIGN KEY (kategori_id, jenis)
        REFERENCES kategori(id, jenis);
CREATE INDEX idx_transaksi_user_kategori ON transaksi(user_id, kategori_id);
