-- Iterasi 3x Apotek Online BPJS: menambah nilai enum di akhir (bukan kolom baru, metadata saja).
-- Jalankan di jam sepi. Sudah diuji di sik_dev.
SET SESSION lock_wait_timeout=5;

ALTER TABLE bridging_resep_apotek_bpjs
  MODIFY iterasi enum('0. Non Iterasi','1. Iterasi','0. Tanpa Iterasi','1. Iterasi 1x','2. Iterasi 2x','3. Iterasi 3x') NOT NULL,
  ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE permintaan_resep_iterasi_bpjs
  MODIFY status_iter enum('Iterasi Ke 1','Iterasi Ke 2','Iterasi Ke 3') DEFAULT NULL,
  ALGORITHM=INPLACE, LOCK=NONE;

-- Rollback (hanya bila belum ada data '3. Iterasi 3x' / 'Iterasi Ke 3'):
-- ALTER TABLE bridging_resep_apotek_bpjs MODIFY iterasi enum('0. Non Iterasi','1. Iterasi','0. Tanpa Iterasi','1. Iterasi 1x','2. Iterasi 2x') NOT NULL;
-- ALTER TABLE permintaan_resep_iterasi_bpjs MODIFY status_iter enum('Iterasi Ke 1','Iterasi Ke 2') DEFAULT NULL;
