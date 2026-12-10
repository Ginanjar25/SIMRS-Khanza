package modif;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Properties untuk koneksiDB yang tidak mem-parse ulang setting/database.xml bila file tidak berubah.
 * Setiap method koneksiDB memanggil prop.loadFromXML(new FileInputStream("setting/database.xml")),
 * dan satu kali parse makan sekitar 18-25 ms. Membuka form besar (misal SEP BPJS, sekitar 190 kali) jadi lambat.
 * Aktif bila setting/database.xml berisi entry CACHESETTINGXML = yes. File di-parse ulang bila ukuran atau
 * waktu ubahnya berbeda, sehingga perubahan database.xml saat aplikasi berjalan tetap terbaca seperti sebelumnya.
 * Bila nonaktif, setiap pemanggilan tetap di-parse (perilaku asli).
 */
public class SettingXmlCache extends Properties {
    private static final long serialVersionUID=1L;
    private static final String FILE="setting/database.xml",KEY="CACHESETTINGXML";
    private boolean aktif=false,sudahdimuat=false;
    private long waktuubah=-1,ukuran=-1;

    /** Dipakai di deklarasi field prop koneksiDB. */
    public static Properties buat(){
        return new SettingXmlCache();
    }

    @Override
    public synchronized void loadFromXML(InputStream in) throws IOException {
        File file=new File(FILE);
        long waktu=file.lastModified(),besar=file.length();
        if(aktif&&sudahdimuat&&waktu==waktuubah&&besar==ukuran){
            in.close();
            return;
        }
        super.loadFromXML(in);
        boolean aktifbaru="yes".equalsIgnoreCase(getProperty(KEY,"no").trim());
        boolean cetak=!sudahdimuat||aktifbaru!=aktif;
        aktif=aktifbaru;
        sudahdimuat=true;
        waktuubah=waktu;
        ukuran=besar;
        if(cetak){
            // Dicetak ke System.err, bukan System.out: method ini dipanggil koneksiDB.condb() sebelum koneksi pertama
            // terbentuk, dan System.out diarahkan ke RedirectSystemOutToDatabase yang memuat kelas akses
            // (akses memanggil condb()), sehingga koneksi database bisa terbuka dua kali.
            System.err.println("Notifikasi : "+KEY+" = "+(aktifbaru?"yes":"no"));
        }
    }
}
