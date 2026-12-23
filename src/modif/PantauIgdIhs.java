package modif;

import fungsi.akses;
import fungsi.koneksiDB;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

/**
 * Pantau registrasi IGD (poli IGDK) yang disimpan sebelum IHS pasien terbit. Registrasi IGD tetap boleh disimpan
 * (pasien langsung ditangani), tetapi NIK/IHS dan Encounter harus tuntas dalam batas waktu (bawaan 30 menit).
 * Data di tabel pantau_igd_ihs; bila tabel belum dibuat, kelas ini diam saja.
 */
public class PantauIgdIhs {
    //diset false saat tabel ternyata belum ada, supaya tidak mencetak error terus-menerus
    private static volatile boolean tabelAda=true;
    private final Connection koneksi=koneksiDB.condb();

    public static class Status {
        /** Menit sejak registrasi disimpan dan batasnya. */
        public int menitBerlalu,batasMenit;

        public boolean lewat(){
            return menitBerlalu>batasMenit;
        }
        /** Sisa menit sebelum batas, negatif bila sudah lewat. */
        public int sisa(){
            return batasMenit-menitBerlalu;
        }
    }

    /** Mencatat registrasi IGD yang disimpan tanpa IHS siap. Tidak ganda bila sudah tercatat. */
    public void catat(String noRawat,String noRm){
        if(!tabelAda){
            return;
        }
        try(PreparedStatement ps=koneksi.prepareStatement(
                "insert ignore into pantau_igd_ihs(no_rawat,no_rkm_medis,dicatat_oleh) values(?,?,?)")){
            ps.setString(1,noRawat);
            ps.setString(2,noRm);
            ps.setString(3,akses.getkode());
            ps.executeUpdate();
            System.out.println("PantauIgdIhs: IGD disimpan tanpa IHS, wajib tuntas dalam 30 menit no_rawat="+noRawat+" rm="+noRm);
        }catch(Exception e){
            gagal(e);
        }
    }

    /** @return null bila No.Rawat tidak dipantau atau sudah tuntas. */
    public Status belumTuntas(String noRawat){
        if(!tabelAda){
            return null;
        }
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select timestampdiff(minute,waktu_simpan,now()),batas_menit from pantau_igd_ihs where no_rawat=? and status='BELUM'")){
            ps.setString(1,noRawat);
            try(ResultSet rs=ps.executeQuery()){
                if(rs.next()){
                    Status s=new Status();
                    s.menitBerlalu=rs.getInt(1);
                    s.batasMenit=rs.getInt(2);
                    return s;
                }
            }
        }catch(Exception e){
            gagal(e);
        }
        return null;
    }

    /** @return No.Rawat yang belum tuntas -> true bila sudah lewat batas waktu. Kosong bila tabel belum ada. */
    public java.util.Map<String,Boolean> semuaBelumTuntas(){
        java.util.Map<String,Boolean> hasil=new java.util.HashMap<>();
        if(!tabelAda){
            return hasil;
        }
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select no_rawat,timestampdiff(minute,waktu_simpan,now())>batas_menit from pantau_igd_ihs where status='BELUM'");
            ResultSet rs=ps.executeQuery()){
            while(rs.next()){
                hasil.put(rs.getString(1),rs.getBoolean(2));
            }
        }catch(Exception e){
            gagal(e);
        }
        return hasil;
    }

    /** Menandai tuntas (IHS dan Encounter sudah terbit). Tidak berefek bila tidak dipantau. */
    public void tuntaskan(String noRawat){
        if(!tabelAda){
            return;
        }
        try(PreparedStatement ps=koneksi.prepareStatement(
                "update pantau_igd_ihs set status='TUNTAS',waktu_tuntas=now() where no_rawat=? and status='BELUM'")){
            ps.setString(1,noRawat);
            if(ps.executeUpdate()>0){
                System.out.println("PantauIgdIhs: tuntas no_rawat="+noRawat);
            }
        }catch(Exception e){
            gagal(e);
        }
    }

    private static void gagal(Exception e){
        String pesan=String.valueOf(e);
        if(pesan.contains("pantau_igd_ihs")&&pesan.contains("doesn't exist")){
            tabelAda=false;
            System.out.println("PantauIgdIhs: tabel pantau_igd_ihs belum dibuat, pantau IGD tidak aktif");
        }else{
            System.out.println("Notifikasi : "+e);
        }
    }
}
