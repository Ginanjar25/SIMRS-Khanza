package modif;

import fungsi.koneksiDB;
import fungsi.sekuel;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

/**
 * Auto isi SOAP (pemeriksaan_ralan) dari Penilaian Awal Medis Rawat Jalan Umum (RMPenilaianAwalMedisRalanDewasa),
 * meniru simpanSOAP/editSOAP/hapusSOAP di Penilaian Awal Medis IGD. Hanya untuk poli di POLI (MCU dan Poli Vaksin),
 * dicek dari reg_periksa.kd_poli. Data berupa 21 nilai sesuai urutan kolom pemeriksaan_ralan
 * (no_rawat,tgl_perawatan,jam_rawat,suhu,tensi,nadi,respirasi,tinggi,berat,spo2,gcs,kesadaran,keluhan,pemeriksaan,
 * alergi,lingkar_perut,rtl,penilaian,instruksi,evaluasi,nip).
 */
public class SoapAwalMedisRalan {
    /** Kode poli yang SOAP-nya diisi otomatis : U0018 MCU, U0035 POLI VAKSIN ICV. */
    public static final String[] POLI={"U0018","U0035"};

    private static final sekuel Sequel=new sekuel();

    private SoapAwalMedisRalan(){
    }

    /** true bila registrasi berada di poli MCU/Vaksin. */
    public static boolean berlaku(String norawat){
        if(norawat==null||norawat.trim().equals("")){
            return false;
        }
        String kdpoli=Sequel.cariIsi("select reg_periksa.kd_poli from reg_periksa where reg_periksa.no_rawat=?",norawat);
        for(String poli:POLI){
            if(poli.equals(kdpoli)){
                return true;
            }
        }
        return false;
    }

    /** Kesadaran form awal medis (Somnolen/Koma) disesuaikan dengan enum pemeriksaan_ralan.kesadaran. */
    public static String kesadaran(String isi){
        if(isi==null){
            return "Compos Mentis";
        }else if(isi.equals("Koma")){
            return "Coma";
        }else if(isi.equals("Somnolen")){
            return "Somnolence";
        }
        return isi;
    }

    /** Menyimpan SOAP baru setelah penilaian awal medis tersimpan. */
    public static void simpan(String[] data){
        if(berlaku(data[0])){
            Sequel.menyimpantf("pemeriksaan_ralan","?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?","Pemeriksaan Ralan",21,data);
        }
    }

    /**
     * Memperbarui SOAP milik penilaian lama (no_rawat, tanggal, jam, dokter sebelum diubah).
     * Bila SOAP lama belum ada (penilaian dibuat sebelum fitur ini), SOAP baru disimpan.
     */
    public static void ubah(String[] data,String norawatlama,String tgllama,String jamlama,String niplama){
        if(!berlaku(data[0])){
            return;
        }
        if(ada(norawatlama,tgllama,jamlama,niplama)){
            String[] isi=new String[23];
            System.arraycopy(data,1,isi,0,19);
            isi[19]=norawatlama;
            isi[20]=tgllama;
            isi[21]=jamlama;
            isi[22]=niplama;
            Sequel.mengedittf("pemeriksaan_ralan","no_rawat=? and tgl_perawatan=? and jam_rawat=? and nip=?",
                "tgl_perawatan=?,jam_rawat=?,suhu_tubuh=?,tensi=?,nadi=?,respirasi=?,tinggi=?,berat=?,spo2=?,gcs=?,kesadaran=?,"+
                "keluhan=?,pemeriksaan=?,alergi=?,lingkar_perut=?,rtl=?,penilaian=?,instruksi=?,evaluasi=?",23,isi);
        }else{
            simpan(data);
        }
    }

    /** Menghapus SOAP milik penilaian yang dihapus. */
    public static void hapus(String norawat,String tgl,String jam,String nip){
        if(berlaku(norawat)){
            Sequel.queryu2tf("delete from pemeriksaan_ralan where no_rawat=? and tgl_perawatan=? and jam_rawat=? and nip=?",4,new String[]{
                norawat,tgl,jam,nip
            });
        }
    }

    private static boolean ada(String norawat,String tgl,String jam,String nip){
        boolean hasil=false;
        PreparedStatement ps=null;
        ResultSet rs=null;
        try {
            ps=koneksiDB.condb().prepareStatement(
                "select 1 from pemeriksaan_ralan where pemeriksaan_ralan.no_rawat=? and pemeriksaan_ralan.tgl_perawatan=? "+
                "and pemeriksaan_ralan.jam_rawat=? and pemeriksaan_ralan.nip=?");
            ps.setString(1,norawat);
            ps.setString(2,tgl);
            ps.setString(3,jam);
            ps.setString(4,nip);
            rs=ps.executeQuery();
            hasil=rs.next();
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
        } finally{
            if(rs!=null){
                try { rs.close(); } catch (Exception e) {}
            }
            if(ps!=null){
                try { ps.close(); } catch (Exception e) {}
            }
        }
        return hasil;
    }
}
