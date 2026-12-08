package modif;

import fungsi.akses;
import fungsi.koneksiDB;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;

/**
 * Jejak kirim/terima JSON ke layanan luar (printer, anjungan, dll) di tabel side_db.trackerjson.
 * Satu baris per tahap (SEBELUM / SESUDAH / HASIL), dikelompokkan lewat modul + no_rawat + waktu.
 * Gagal mencatat tidak boleh mengganggu proses utama: kesalahan hanya ditulis di konsol.
 */
public class TrackerJson {
    private static final String DDL =
        "CREATE TABLE IF NOT EXISTS side_db.trackerjson (" +
        " id BIGINT NOT NULL AUTO_INCREMENT," +
        " waktu DATETIME(3) NOT NULL," +
        " modul VARCHAR(50) NOT NULL DEFAULT ''," +
        " no_rawat VARCHAR(17) NOT NULL DEFAULT ''," +
        " tahap VARCHAR(10) NOT NULL DEFAULT ''," +
        " url VARCHAR(255) NOT NULL DEFAULT ''," +
        " http_kode INT NULL," +
        " durasi_ms INT NULL," +
        " isi MEDIUMTEXT NULL," +
        " ip_pc VARCHAR(45) NOT NULL DEFAULT ''," +
        " petugas VARCHAR(30) NOT NULL DEFAULT ''," +
        " PRIMARY KEY (id)," +
        " KEY idx_no_rawat (no_rawat)," +
        " KEY idx_waktu (waktu)" +
        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4";
    private static boolean tabelSiap = false, galatDitulis = false;

    /**
     * Simpan satu jejak. httpKode / durasiMs boleh null (misal tahap SEBELUM).
     * Contoh: TrackerJson.catat("CETAK_LABEL_RAJAL", noRawat, "SEBELUM", url, null, null, jsonDikirim);
     */
    public static void catat(String modul, String noRawat, String tahap, String url, Integer httpKode, Integer durasiMs, String isi) {
        Connection koneksi = koneksiDB.condb();
        PreparedStatement ps = null;
        try {
            if (!tabelSiap) {
                try (Statement st = koneksi.createStatement()) {
                    st.execute(DDL);
                }
                tabelSiap = true;
            }
            ps = koneksi.prepareStatement(
                "insert into side_db.trackerjson (waktu, modul, no_rawat, tahap, url, http_kode, durasi_ms, isi, ip_pc, petugas) " +
                "values (now(3), ?, ?, ?, ?, ?, ?, ?, ?, ?)");
            ps.setString(1, potong(modul, 50));
            ps.setString(2, potong(noRawat, 17));
            ps.setString(3, potong(tahap, 10));
            ps.setString(4, potong(url, 255));
            ps.setObject(5, httpKode);
            ps.setObject(6, durasiMs);
            ps.setString(7, isi);
            ps.setString(8, potong(akses.getalamatip(), 45));
            ps.setString(9, potong(akses.getkode(), 30));
            ps.executeUpdate();
        } catch (Exception e) {
            // cukup sekali per aplikasi dibuka, agar konsol tidak penuh bila tabel bermasalah
            if (!galatDitulis) {
                galatDitulis = true;
                System.out.println("Notifikasi TrackerJson : " + e);
            }
        } finally {
            try {
                if (ps != null) {
                    ps.close();
                }
            } catch (Exception e) {
                System.out.println("Notifikasi : " + e);
            }
        }
    }

    private static String potong(String s, int maks) {
        s = s == null ? "" : s;
        return s.length() > maks ? s.substring(0, maks) : s;
    }
}
