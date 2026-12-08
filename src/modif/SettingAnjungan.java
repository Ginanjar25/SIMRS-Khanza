package modif;

import AESsecurity.EnkripsiAES;
import com.mysql.jdbc.jdbc2.optional.MysqlDataSource;
import java.io.FileInputStream;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Setting antrean anjungan dari setting/database.xml, dipisah dari fungsi.koneksiDB supaya file asli Khanza tidak berubah.
 * AKTIFKANANJUNGAN (yes/no, teks biasa), SECRETKODEBOOKING (terenkripsi EnkripsiAES),
 * alamat server antrean per tujuan (lihat urlAntreanPoli / urlAntreanAnjungan / urlAntreanIGD).
 */
public class SettingAnjungan {
    private static final String BERKAS="setting/database.xml";

    private static Properties baca() throws Exception {
        Properties prop=new Properties();
        try (FileInputStream berkas=new FileInputStream(BERKAS)) {
            prop.loadFromXML(berkas);
        }
        return prop;
    }

    /** true bila fitur Antrean Anjungan diaktifkan (AKTIFKANANJUNGAN = yes). Bila entry tidak ada, fitur nonaktif. */
    public static boolean aktif(){
        try {
            return baca().getProperty("AKTIFKANANJUNGAN","no").trim().equalsIgnoreCase("yes");
        } catch (Exception e) {
            return false;
        }
    }

    /** Secret kode booking anjungan, sama dengan booking.secret aplikasi anjungan. Kosong bila belum diisi. */
    public static String secretKodeBooking(){
        try {
            return EnkripsiAES.decrypt(baca().getProperty("SECRETKODEBOOKING"));
        } catch (Exception e) {
            return "";
        }
    }

    /*
     * Alamat server antrean (teks biasa, tanpa "/" di akhir), dipisah per tujuan agar bisa dimigrasi bertahap:
     * - URLAPIANTRIANPOLI      : display poli (POST /poli/{ruang}).                       Bila kosong: URLAPIANTRIAN.
     * - URLAPIANTRIANANJUNGAN  : display FO + anjungan (GET/POST /tutup, antrean dokter). Bila kosong: URLAPIANJUNGAN + "/callQueue",
     *                            bila itu juga kosong: URLAPIANTRIAN.
     * - URLAPIANTRIANIGD       : display IGD (POST /igd).                                 Bila kosong: URLAPIANTRIAN.
     * Contoh: URLAPIANTRIANPOLI = http://192.168.106.245:3000/callQueue (server lama),
     *         URLAPIANTRIANANJUNGAN = http://192.168.106.3:8012/callQueue (aplikasi anjungan).
     */

    /** Alamat server antrean untuk display poli. */
    public static String urlAntreanPoli(){
        return urlAntrean("URLAPIANTRIANPOLI",false);
    }

    /** Alamat server antrean untuk display FO + anjungan (buka/tutup antrean dokter). */
    public static String urlAntreanAnjungan(){
        return urlAntrean("URLAPIANTRIANANJUNGAN",true);
    }

    /** Alamat server antrean untuk display IGD. */
    public static String urlAntreanIGD(){
        return urlAntrean("URLAPIANTRIANIGD",false);
    }

    /** Nama entry database.xml yang benar-benar dipakai untuk alamat di atas, untuk pesan ke petugas. */
    public static String sumberUrlAntrean(String kunci,boolean dariAnjungan){
        try {
            Properties prop=baca();
            if(!rapikan(prop.getProperty(kunci)).isEmpty()){
                return kunci;
            }
            if(dariAnjungan&&!rapikan(prop.getProperty("URLAPIANJUNGAN")).isEmpty()){
                return "URLAPIANJUNGAN (+ /callQueue)";
            }
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
        }
        return "URLAPIANTRIAN";
    }

    private static String urlAntrean(String kunci,boolean dariAnjungan){
        try {
            Properties prop=baca();
            String url=rapikan(prop.getProperty(kunci));
            if(url.isEmpty()&&dariAnjungan){
                String anjungan=rapikan(prop.getProperty("URLAPIANJUNGAN"));
                if(!anjungan.isEmpty()){
                    url=anjungan+"/callQueue";
                }
            }
            if(url.isEmpty()){
                url=rapikan(prop.getProperty("URLAPIANTRIAN"));
            }
            return url;
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
            return "";
        }
    }

    private static String rapikan(String url){
        url=url==null?"":url.trim();
        while(url.endsWith("/")){
            url=url.substring(0,url.length()-1);
        }
        return url;
    }

    /**
     * Koneksi tersendiri (bukan koneksi bersama koneksiDB.condb()), wajib ditutup pemanggil.
     * Untuk transaksi yang tidak boleh tercampur query lain. Alamat dan user sama dengan koneksiDB.condb().
     */
    public static Connection koneksiBaru() throws SQLException {
        try {
            Properties prop=baca();
            MysqlDataSource sumber=new MysqlDataSource();
            sumber.setURL("jdbc:mysql://"+EnkripsiAES.decrypt(prop.getProperty("HOST"))+":"+EnkripsiAES.decrypt(prop.getProperty("PORT"))+"/"+
                EnkripsiAES.decrypt(prop.getProperty("DATABASE"))+"?zeroDateTimeBehavior=convertToNull&autoReconnect=true&useCompression=true");
            sumber.setUser(EnkripsiAES.decrypt(prop.getProperty("USER")));
            sumber.setPassword(EnkripsiAES.decrypt(prop.getProperty("PAS")));
            return sumber.getConnection();
        } catch (SQLException e) {
            throw e;
        } catch (Exception e) {
            throw new SQLException("Setting database tidak bisa dibaca : "+e.getMessage(),e);
        }
    }
}
