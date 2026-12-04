# Tutorial UAT Bridging Apotek Online BPJS - SIMRS Khanza RSPW

30 November 2026

Panduan menjalankan setiap butir "Checklist UAT Bridging Apotek" (Web Service Apotek 2.0) memakai menu yang sudah ada di SIMRS Khanza RSPW, beserta bukti yang perlu diambil.

## Persiapan

Semua uji dijalankan di PC dan database **development**, memakai URL Apotek BPJS development, bukan production.

1. **Setting PC penguji** (`setting/database.xml`):
   - `URLAPIAPOTEKBPJS` berisi URL service Apotek development dari BPJS.
   - `CONSIDAPIAPOTEKBPJS`, `SECRETKEYAPIAPOTEKBPJS`, `USERKEYAPIAPOTEKBPJS` terisi (terenkripsi).
   - `AKTIFKANAPOTEKONLINEBPJS` = `yes`, lalu buka ulang aplikasi. Tanpa ini menu Resep Obat, Obat ApOL, Riwayat Pelayanan Obat, Permintaan Resep Iterasi, dan tombol **Obat 23 Hari BPJS** tidak aktif.
   - Pastikan kode PPK apotek (`KODEPPKAPOTEKBPJS`) sudah benar, karena dipakai form Resep Obat Apotek BPJS.
2. **Akses user**: user penguji punya hak ke semua menu "... Apotek BPJS", Daftar Permintaan Resep, dan Kamar Inap.
3. **Data pasien uji** (siapkan sebelum hari UAT, catat No. Rawat, No. SEP, No. Kartu):
   - Pasien A: rawat jalan BPJS (RJTL), peserta aktif, status PRB, SEP hari ini.
   - Pasien B: rawat jalan BPJS dengan obat kronis/kemoterapi untuk resep iterasi.
   - Pasien C: rawat inap BPJS (RITL) dengan SEP rawat inap.
   - Pasien D: peserta tidak aktif / non PRB, untuk skenario validasi kepesertaan.
   - Pasien E: SEP lebih dari 15 hari yang lalu, untuk validasi batas tanggal.
4. **Mapping obat**: obat yang akan diresepkan sudah dimapping di menu **Mapping Obat Apotek BPJS**. Obat yang belum dimapping tidak ikut terkirim.
5. **Cara mengambil bukti** untuk setiap butir:
   - Screen capture form beserta pesan respon BPJS (pesan muncul sebagai "Respon Server BPJS : ..."). Gunakan `Win + Shift + S`, simpan dengan nama `<no butir>_<nama singkat>.png`, misalnya `09-07_batas_iterasi.png`.
   - Untuk insert/hapus (POST/DELETE), request dan response yang sudah didekripsi juga tersimpan otomatis di tabel `trackerjson`. Cek dengan `SELECT * FROM trackerjson ORDER BY 1 DESC LIMIT 20;` di database development. Pencarian (GET) tidak tercatat di sana, jadi cukup screenshot.

## Butir 1-6: Referensi

Keenam butir ini hanya pencarian (GET): buka menu, isi kata kunci, tekan Enter atau tombol cari, lalu screenshot tabel hasilnya.

| No | Butir checklist | Menu | Langkah | Hasil yang diharapkan |
| --- | --- | --- | --- | --- |
| 1 | Get Referensi Apotek | Referensi Setting PPK Apotek BPJS | Isi **Kode PPK Apotek Faskes** dengan kode apotek RS, cari | Tampil data setting apotek RS (endpoint `/referensi/settingppk/read/{kode}`) |
| 2 | Get Referensi PPK | Referensi Faskes Apotek BPJS | Isi **Faskes** dengan sebagian nama faskes (contoh: nama kota), cari | Tampil daftar faskes FKTP dan FKTL (`/referensi/ppk/1/...` dan `/referensi/ppk/2/...`) |
| 3 | Get Referensi Obat | Referensi Obat Apotek BPJS (juga Referensi DPHO Apotek BPJS) | Pilih **Jenis** (PRB / Kronis Belum Stabil / Kemoterapi), **Tanggal** hari ini, **Keyword** nama obat, cari | Tampil daftar obat sesuai jenis (`/referensi/obat/{jenis}/{tgl}/{keyword}`). Ulangi untuk ketiga jenis |
| 4 | Get Referensi Poli | Referensi Poli Apotek BPJS | Isi **Key Word** nama poli (contoh: "dalam"), cari | Tampil kode dan nama poli (`/referensi/poli/{keyword}`) |
| 5 | Get No Kunjungan / SEP | Pencarian SEP Apotek BPJS | Isi **Nomor SEP** pasien A, cari | Tampil data kunjungan SEP pasien (`/sep/{nosep}`) |
| 6 | Get Referensi Spesialis | Referensi Spesialistik Apotek BPJS | Buka menu, cari tanpa filter atau isi nama spesialis | Tampil daftar poli spesialis (`/referensi/spesialistik`) |

## Butir 9: Insert Resep

Resep dikirim lewat dua jalur: rawat jalan dari Daftar Permintaan Resep, rawat inap dari Kamar Inap. Keduanya memanggil `/sjpresep/v3/insert`.

**Jalur rawat jalan (RJTL)**

1. Buka **Daftar Permintaan Resep**, tab Rawat Jalan, pilih resep pasien BPJS yang statusnya **Sudah Terlayani**.
2. Klik tombol **Obat 23 Hari BPJS**. Form Input Resep Apotek BPJS terbuka dengan No. SEP, Tanggal SEP, Asal Poli, dan Dokter DPJP terisi.
3. Pilih **Jenis Obat**, **Iterasi**, cek **No.Resep**, **Tgl.Resep**, dan **Pelayanan**, isi jumlah obat.
4. Klik **Simpan** (Alt+S). Aplikasi mengirim resep, lalu mengirim obatnya (dipakai juga untuk butir 12).
5. Screenshot pesan "Respon Server BPJS : ..." dan pesan "Data Obat Apotek Online BPJS berhasil disimpan".

**Jalur rawat inap (RITL)**

1. Buka **Kamar Inap**, pilih pasien BPJS rawat inap, klik kanan, pilih menu **Apotek BPJS**.
2. Isi Jenis Resep, Iterasi **0. Non Iterasi**, No. Resep (nota piutang), Dokter DPJP, Poli, lalu Simpan.
3. Screenshot pesan respon BPJS dan baris resep yang muncul di tabel.

**Resep iterasi (kronis / kemoterapi)**

1. Di jalur rawat jalan, pilih Jenis Obat **Kronis Belum Stabil** atau **Kemoterapi** dan Iterasi **1. Iterasi 1x** atau **2. Iterasi 2x**, lalu Simpan.
2. Muncul pesan "Silahkan melanjutkan untuk menyimpan permintaan resep iterasi" dan form **Permintaan Obat Iterasi BPJS**. Isi **Tgl.Iterasi**, Simpan.
3. Resep iterasi berikutnya muncul di menu **Permintaan Resep Iterasi Apotek BPJS** dan di Daftar Permintaan Resep (kolom Iterasi). Layani, lalu kirim lagi lewat **Obat 23 Hari BPJS**.
4. Aplikasi hanya mengizinkan pengambilan iterasi paling cepat 3 hari sebelum jatuh tempo (30 hari). Lihat bagian terakhir untuk cara menguji iterasi 2 dan 3 di hari yang sama.

| No | Skenario | Cara menguji | Hasil yang diharapkan |
| --- | --- | --- | --- |
| 9.1 | Pembuatan resep RJTL | Jalur rawat jalan, pasien A, Iterasi 0 | Resep tersimpan, keluar No. SEP Apotek |
| 9.2 | Pembuatan resep RITL | Jalur rawat inap, pasien C | Resep tersimpan, keluar No. SEP Apotek |
| 9.3 | Pembuatan resep RJTP | Jalur rawat jalan dengan SEP/rujukan asal FKTP (perlu konfirmasi BPJS, lihat bagian terakhir) | Resep tersimpan |
| 9.4 | Resep iterasi 1 (kemo / kronis) | Resep iterasi langkah 1-2, pasien B | Resep tersimpan dengan iterasi, permintaan iterasi tercatat |
| 9.5 | Resep iterasi 2 | Kirim resep iterasi lanjutan pertama (langkah 3) | Resep iterasi ke-2 diterima BPJS |
| 9.6 | Resep iterasi 3 | Kirim resep iterasi lanjutan kedua (resep awal Iterasi 2x) | Resep iterasi ke-3 diterima BPJS |
| 9.7 | Validasi melebihi batas iterasi | Kirim lagi resep iterasi setelah semua jatah iterasi terpakai | Ditolak BPJS, pesan batas iterasi |
| 9.8 | Validasi no resep sudah digunakan | Kirim resep baru dengan No.Resep yang sama dengan resep 9.1 | Ditolak BPJS, pesan no resep sudah dipakai |
| 9.9 | Validasi resep lebih dari 15 hari dari tanggal SEP | Pasien E, Tgl.Resep/Pelayanan lebih dari 15 hari setelah Tanggal SEP | Ditolak BPJS |
| 9.10 | Validasi obat PRB membaca status PRB | Jenis Obat **1. Obat PRB** untuk pasien bukan peserta PRB (pasien D) | Ditolak BPJS, peserta bukan PRB |
| 9.11 | Validasi status keaktifan peserta | Resep untuk peserta tidak aktif (pasien D) | Ditolak BPJS, peserta tidak aktif |
| 9.12 | Validasi kode jenis obat tidak sesuai | Pilih Jenis Obat yang tidak sesuai dengan kunjungan/peserta | Ditolak BPJS, jenis obat tidak sesuai |
| 9.13 | Validasi SEP RITL tidak boleh iterasi | Jalur rawat inap, pilih Iterasi **1. Iterasi** | Ditolak BPJS |

Untuk skenario validasi (9.7-9.13), bukti yang dicari adalah pesan penolakan dari BPJS. Bila aplikasi sudah menolak sebelum mengirim, screenshot pesan aplikasi dan tulis di keterangan "ditolak aplikasi sebelum dikirim".

## Butir 10-11: Daftar dan Hapus Resep

| No | Skenario | Menu | Langkah | Hasil yang diharapkan |
| --- | --- | --- | --- | --- |
| 10 | Pencarian data resep | Resep Obat Apotek BPJS | Pilih **Jenis** (Semua), rentang tanggal **Resep** yang mencakup resep butir 9, cari | Resep yang dikirim di butir 9 tampil (`/daftarresep`) |
| 11.1 | Hapus resep | Obat ApOL Apotek BPJS | Tab Data Resep Obat, pilih resep uji, buka panel detail obat (tombol panah di kanan tabel), klik **Hapus** (Alt+H), konfirmasi | Obat dan resep terhapus di BPJS (`/pelayanan/obat/hapus` lalu `/hapusresep`), baris hilang dari tabel |
| 11.2 | Validasi hapus resep yang sudah diverifikasi | Obat ApOL Apotek BPJS | Pilih resep yang sudah diverifikasi BPJS, Hapus | Ditolak BPJS, resep sudah diverifikasi |

- Pakai **Obat ApOL Apotek BPJS** untuk hapus, karena form ini ikut membersihkan data lokal (resep, obat, piutang). Menu Resep Obat Apotek BPJS juga punya tombol Hapus, tetapi hanya menghapus resep di BPJS, data resep di SIMRS tidak ikut terhapus.
- Untuk 11.2, minta penguji BPJS memverifikasi satu resep uji lebih dulu. Status bisa dicek di Monitoring Klaim (butir 16).

## Butir 12-14: Data Obat

Obat dikirim otomatis saat Simpan di form Input Resep Apotek BPJS (jalur rawat jalan butir 9): non racikan ke `/obatnonracikan/v3/insert`, racikan ke `/obatracikan/v3/insert`. Hapus dan pencarian obat ada di menu **Daftar Pelayanan Obat Apotek BPJS**.

| No | Skenario | Cara menguji | Hasil yang diharapkan |
| --- | --- | --- | --- |
| 12.1 | Insert obat non racikan / racikan | Kirim satu resep berisi obat non racikan dan satu resep berisi racikan | Pesan "Data Obat Apotek Online BPJS berhasil disimpan" |
| 12.2 | Validasi peserta mendapat obat yang sama | Kirim obat yang sama untuk peserta yang sama dalam periode obat sebelumnya belum habis | Ditolak BPJS, obat sudah diberikan |
| 12.3 | Validasi kode obat tidak sesuai jenis resep | Resep jenis PRB berisi obat yang hanya ada di referensi Kemoterapi/Kronis (cek di Referensi Obat, butir 3) | Ditolak BPJS, obat tidak sesuai jenis resep |
| 12.4 | Validasi tambah obat setelah diverifikasi | Kirim obat ke resep yang sudah diverifikasi BPJS | Ditolak BPJS |
| 12.5 | Entri obat iterasi 1 | Obat ikut terkirim saat resep iterasi lanjutan pertama dikirim (butir 9.5) | Obat tersimpan |
| 12.6 | Entri obat iterasi 2 | Obat ikut terkirim saat resep iterasi lanjutan kedua dikirim (butir 9.6) | Obat tersimpan |
| 12.7 | Validasi obat di luar referensi iterasi | Pada resep iterasi lanjutan, tambahkan obat yang tidak ada di resep awal | Ditolak BPJS, obat bukan bagian resep iterasi |
| 13.1 | Hapus obat non racikan / racikan | Daftar Pelayanan Obat Apotek BPJS: isi **Nomor SEP Apotek**, cari, pilih satu obat, **Hapus** | Obat terhapus (`/pelayanan/obat/hapus`) |
| 13.2 | Validasi hapus obat setelah diverifikasi | Sama dengan 13.1, untuk resep yang sudah diverifikasi | Ditolak BPJS |
| 14 | Pencarian data obat | Daftar Pelayanan Obat Apotek BPJS: isi Nomor SEP Apotek resep uji, cari | Daftar obat resep tampil (`/pelayanan/obat/daftar/{nosep}`) |

Nomor SEP Apotek didapat dari respon simpan resep (butir 9) atau dari kolom No.SEP Apotek di menu Obat ApOL Apotek BPJS.

## Butir 15-16: Riwayat dan Monitoring

| No | Skenario | Menu | Langkah | Hasil yang diharapkan |
| --- | --- | --- | --- | --- |
| 15 | Riwayat pelayanan obat peserta | Riwayat Pelayanan Obat Apotek BPJS | Isi **No Kartu** pasien A, rentang **Tanggal** yang mencakup tanggal uji, cari | Riwayat obat peserta tampil, termasuk obat dari butir 12 (`/riwayatobat/{tgl1}/{tgl2}/{nokartu}`) |
| 16 | Monitoring data klaim (baru / verifikasi) | Monitoring Klaim Apotek BPJS | Pilih **Tahun & Bulan** uji, **Jenis Obat** 0. Semua, **Status** 0. Belum diverifikasi, cari. Ulangi dengan 1. Sudah Verifikasi | Tampil daftar klaim untuk tiap status (`/monitoring/klaim/{bulan}/{tahun}/{jenis}/{status}`). Ambil dua screenshot, satu per status |

## Urutan pengerjaan dan pengisian checklist

Kerjakan sesuai urutan berikut agar data yang dibutuhkan butir berikutnya sudah ada:

1. Referensi: butir 1-6.
2. Resep dan obat berhasil: 9.1, 12.1 (racikan dan non racikan), 9.2, 9.3, lalu 10, 14, 15.
3. Iterasi: 9.4, 9.5, 9.6, 12.5, 12.6, lalu validasi 9.7 dan 12.7.
4. Validasi resep dan obat: 9.8-9.13, 12.2, 12.3.
5. Minta penguji BPJS memverifikasi satu resep uji, lalu 11.2, 12.4, 13.2, dan 16 (kedua status).
6. Hapus terakhir: 13.1, lalu 11.1, karena resep yang dihapus tidak bisa dipakai lagi untuk butir lain.

Cara mengisi lembar "Checklist UAT Bridging Apotek":

- **Hasil**: "Sesuai" bila respon sama dengan kolom Hasil yang diharapkan. Untuk skenario validasi, penolakan BPJS berarti Sesuai.
- **Keterangan**: salin pesan respon BPJS apa adanya, ditambah No. SEP Apotek atau No. Resep yang dipakai.
- **Screen capture**: tempel gambar sesuai nama file butirnya di kolom "Screen capture hasil pengujian".
- Catatan, saran, dan kesimpulan diisi bersama penguji PMR dan ITHD KC di akhir sesi.

## Perlu dikonfirmasi sebelum UAT

- [ ] **9.3 RJTP**: skenario resep RJTP untuk rumah sakit seperti apa (SEP asal FKTP, atau resep PRB rujuk balik)? Tanyakan ke BPJS.
- [ ] **Iterasi 2 dan 3 di hari yang sama**: aplikasi menolak pengambilan iterasi sebelum H-3 jatuh tempo (30 hari). Tanyakan apakah boleh memakai resep iterasi lama, atau tanggal resep awal disesuaikan di database development.
- [ ] **Iterasi 3**: pilihan Iterasi di form hanya sampai **2. Iterasi 2x**, jadi "iterasi 3" diuji sebagai pengambilan ketiga dari resep Iterasi 2x. Pastikan tafsiran ini sama dengan penguji BPJS.
- [ ] **12.4 tambah obat**: cek dulu di development apakah form bisa mengirim obat tambahan ke resep yang sudah ada. Bila tidak bisa, catat sebagai keterbatasan aplikasi.
- [ ] **Resep terverifikasi**: jadwalkan dengan BPJS siapa yang memverifikasi resep uji dan kapan, karena butir 11.2, 12.4, 13.2, dan 16 bergantung padanya.
