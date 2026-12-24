package modif;

import fungsi.koneksiDB;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

/**
 * Sakelar Encounter TPP (lampu IHS/Encounter, kunci cetak barcode & Bridging SEP, otorisasi) untuk semua PC,
 * disimpan di tabel setting_encounter_tpp (satu baris, DDL di docs/dev/ddl-setting-encounter-tpp.sql).
 * Nilai di-cache beberapa detik karena dicek berulang; perubahan di database sampai ke semua PC dalam
 * waktu kurang dari satu menit, tanpa restart. Tabel belum ada atau database tidak terbaca : fitur dianggap
 * mati (nilai terakhir yang berhasil dibaca dipakai bila ada), agar pendaftaran tidak tertahan.
 */
public final class SettingEncounterTPP {
    private static final long UMUR_CACHE=30000; //milidetik
    private static boolean nilai=false;
    private static long terakhirBaca=0;

    private SettingEncounterTPP(){
    }

    public static synchronized boolean aktif(){
        long sekarang=System.currentTimeMillis();
        if(terakhirBaca!=0&&sekarang-terakhirBaca<UMUR_CACHE){
            return nilai;
        }
        terakhirBaca=sekarang; //juga saat gagal, supaya tidak mengulang kueri yang gagal di setiap pengecekan
        try(PreparedStatement ps=koneksiDB.condb().prepareStatement("select aktif from setting_encounter_tpp where id=1");
                ResultSet rs=ps.executeQuery()){
            nilai=rs.next()&&rs.getString(1).equals("1");
        }catch(Exception e){
            if(!String.valueOf(e.getMessage()).contains("doesn't exist")){
                System.out.println("Notifikasi : "+e);
            }
        }
        return nilai;
    }

    /**
     * Mengubah sakelar untuk semua PC. Nilai di PC ini langsung berlaku, PC lain mengikuti setelah cache habis (30 detik).
     * @return false bila gagal tersimpan (misalnya tabel belum dibuat).
     */
    public static synchronized boolean ubah(boolean aktifBaru,String oleh){
        try(PreparedStatement ps=koneksiDB.condb().prepareStatement(
                "insert into setting_encounter_tpp(id,aktif,diubah_oleh) values(1,?,?) on duplicate key update aktif=values(aktif),diubah_oleh=values(diubah_oleh)")){
            ps.setString(1,aktifBaru?"1":"0");
            ps.setString(2,oleh);
            ps.executeUpdate();
            nilai=aktifBaru;
            terakhirBaca=System.currentTimeMillis();
            System.out.println("SettingEncounterTPP: Encounter TPP "+(aktifBaru?"DIAKTIFKAN":"DIMATIKAN")+" oleh "+oleh);
            EncounterTPP.kabariSakelar(); //form yang sedang terbuka di PC ini langsung mengikuti
            return true;
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
            return false;
        }
    }
}
