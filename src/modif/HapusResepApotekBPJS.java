package modif;

import fungsi.koneksiDB;
import java.sql.PreparedStatement;

/**
 * Menghapus data lokal resep Apotek Online BPJS setelah /hapusresep di BPJS berhasil.
 * Tanpa ini baris bridging_resep_apotek_bpjs dan obatnya tertinggal, sehingga resep_obat tidak bisa dihapus (FK RESTRICT).
 * permintaan_resep_iterasi_bpjs ikut terhapus lewat FK CASCADE.
 */
public class HapusResepApotekBPJS {
    private static final String[] TABEL={
        "bridging_resep_apotek_bpjs_nonracikan","bridging_resep_apotek_bpjs_racikan","bridging_resep_apotek_bpjs"
    };

    public static void hapusLokal(String nosepapotek){
        PreparedStatement ps=null;
        for(String tabel:TABEL){
            try {
                ps=koneksiDB.condb().prepareStatement("delete from "+tabel+" where no_sep_apotek=?");
                ps.setString(1,nosepapotek);
                ps.executeUpdate();
            } catch (Exception e) {
                System.out.println("Notifikasi : "+e);
            } finally{
                try {
                    if(ps!=null){
                        ps.close();
                    }
                } catch (Exception e) {
                }
            }
        }
    }
}
