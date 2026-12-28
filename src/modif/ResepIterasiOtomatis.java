package modif;

import fungsi.akses;
import fungsi.koneksiDB;
import fungsi.sekuel;
import fungsi.validasi;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JOptionPane;

/**
 * Membuat resep iterasi Apotek Online BPJS otomatis saat resep awal yang dokter beri Iterasi 1x/2x divalidasi farmasi,
 * menggantikan pengisian manual form Permintaan Iterasi Resep.
 * Iterasi Ke 1 bertanggal resep = tanggal validasi + 30 hari, Iterasi Ke 2 = + 60 hari, status Belum Terlayani.
 * Isi obat non racikan = obat yang divalidasi (detail_pemberian_obat + obat kronis resep), racikan disalin dari resep dokter.
 * Dicatat di side_db.resep_obat_iterasi, lalu disalin ke permintaan_resep_iterasi_bpjs setelah resep awal tercatat di
 * bridging_resep_apotek_bpjs (foreign key tabel tersebut), lihat salinKeBpjs.
 */
public final class ResepIterasiOtomatis {
    private static final sekuel Sequel=new sekuel();

    private ResepIterasiOtomatis(){}

    /** Dipanggil setelah validasi resep berhasil (commit): buat resep iterasi bila dokter memilih Iterasi 1x/2x. */
    public static void setelahValidasi(String noresep){
        if(noresep==null||noresep.equals("")||!koneksiDB.AKTIFKANAPOTEKONLINEBPJS()){
            return;
        }
        String iter=Sequel.cariIsi("select resep_obat_info.iter from side_db.resep_obat_info where resep_obat_info.no_resep=?",noresep);
        if("1".equals(iter)||"2".equals(iter)){
            buatDanCetak(noresep,Integer.parseInt(iter));
        }
    }

    /**
     * Buat resep iterasi (bila belum ada), cetak bukti antrian, dan salin ke permintaan_resep_iterasi_bpjs bila resep awal
     * sudah tercatat di Apotek Online BPJS. Dipanggil setelah validasi dan setelah simpan Input Resep Apotek Online BPJS.
     * @param iterasi jumlah iterasi (1 atau 2)
     * @return true bila resep iterasi sudah ada atau berhasil dibuat, false bila gagal/tidak bisa (pakai form manual)
     */
    public static boolean buatDanCetak(String noresep,int iterasi){
        if(noresep==null||noresep.equals("")||iterasi<1||iterasi>2){
            return false;
        }
        try {
            if(sudahAda(noresep)){
                salinKeBpjs(noresep);
                return true;
            }
            List<String> dibuat=buat(noresep,iterasi);
            if(dibuat.isEmpty()){
                return false;
            }
            salinKeBpjs(noresep);
            StringBuilder pesan=new StringBuilder("Resep iterasi BPJS dibuat otomatis :\n");
            for(String baris:dibuat){
                pesan.append("- ").append(baris.split("\\|")[1]).append(" No. ").append(baris.split("\\|")[0])
                     .append(", jatuh tempo ").append(baris.split("\\|")[2]).append("\n");
            }
            pesan.append("\nBukti antrian iterasi akan dicetak untuk diberikan ke pasien.");
            JOptionPane.showMessageDialog(null,pesan.toString(),"Resep Iterasi BPJS",JOptionPane.INFORMATION_MESSAGE);
            for(String baris:dibuat){
                cetakBukti(baris.split("\\|")[0]);
            }
            return true;
        } catch (Exception e) {
            System.out.println("Notifikasi Resep Iterasi Otomatis : "+e);
        }
        return false;
    }

    /**
     * @return daftar "no_resep|status_iter|jatuh tempo dd-mm-yyyy" resep iterasi yang dibuat (kosong bila tidak perlu/sudah ada/gagal)
     */
    static List<String> buat(String noresepawal,int iterasi) throws Exception{
        List<String> hasil=new ArrayList<>();
        String iter=""+iterasi;
        // sudah punya resep iterasi, atau resep ini sendiri resep iterasi
        if(sudahAda(noresepawal)||ResepIterasiBPJS.isIterasi(noresepawal)){
            return hasil;
        }
        Connection koneksi=koneksiDB.condb();
        String norawat="",kddokter="",tglvalidasi="",jam="",alergi="";
        PreparedStatement ps=null;
        ResultSet rs=null;
        try {
            ps=koneksi.prepareStatement("select resep_obat.no_rawat,resep_obat.kd_dokter,resep_obat.tgl_perawatan,resep_obat.jam,ifnull(resep_obat.alergi,'') "+
                "from resep_obat where resep_obat.no_resep=? and resep_obat.status='ralan' and resep_obat.tgl_perawatan<>'0000-00-00'");
            ps.setString(1,noresepawal);
            rs=ps.executeQuery();
            if(rs.next()){
                norawat=rs.getString(1);
                kddokter=rs.getString(2);
                tglvalidasi=rs.getString(3);
                jam=rs.getString(4);
                alergi=rs.getString(5);
            }
        } finally {
            tutup(rs,ps);
        }
        if(norawat.equals("")){
            return hasil;
        }

        List<String[]> obat=obatTervalidasi(koneksi,noresepawal,norawat,tglvalidasi,jam);
        boolean adaracikan=Sequel.cariInteger("select count(*) from resep_dokter_racikan where resep_dokter_racikan.no_resep=?",noresepawal)>0;
        if(obat.isEmpty()&&!adaracikan){
            return hasil;
        }

        boolean autocommit=koneksi.getAutoCommit();
        koneksi.setAutoCommit(false);
        try {
            for(int ke=1;ke<=Integer.parseInt(iter);ke++){
                String tglresep=Sequel.cariIsi("select date_add(?,interval "+(ResepIterasiBPJS.HARI_OBAT*ke)+" day)",tglvalidasi);
                String noresep=simpanResep(koneksi,tglresep,jam,norawat,kddokter,alergi);
                for(String[] baris:obat){
                    jalankan(koneksi,"insert into resep_dokter(no_resep,kode_brng,jml,aturan_pakai) values(?,?,?,?)",noresep,baris[0],baris[1],baris[2]);
                }
                if(adaracikan){
                    jalankan(koneksi,"insert into resep_dokter_racikan(no_resep,no_racik,nama_racik,kd_racik,jml_dr,aturan_pakai,keterangan) "+
                        "select ?,no_racik,nama_racik,kd_racik,jml_dr,aturan_pakai,keterangan from resep_dokter_racikan where no_resep=?",noresep,noresepawal);
                    jalankan(koneksi,"insert into resep_dokter_racikan_detail(no_resep,no_racik,kode_brng,p1,p2,kandungan,jml) "+
                        "select ?,no_racik,kode_brng,p1,p2,kandungan,jml from resep_dokter_racikan_detail where no_resep=?",noresep,noresepawal);
                }
                String status="Iterasi Ke "+ke;
                jalankan(koneksi,"insert into side_db.resep_obat_iterasi(no_resep_awal,no_resep,status_iter) values(?,?,?)",noresepawal,noresep,status);
                hasil.add(noresep+"|"+status+"|"+Sequel.cariIsi("select date_format(?,'%d-%m-%Y')",tglresep));
            }
            koneksi.commit();
        } catch (Exception e) {
            koneksi.rollback();
            hasil.clear();
            System.out.println("Notifikasi Resep Iterasi Otomatis : "+e);
            JOptionPane.showMessageDialog(null,"Resep iterasi BPJS gagal dibuat otomatis, silahkan buat lewat Permintaan Iterasi Resep.\n"+e.getMessage());
        } finally {
            koneksi.setAutoCommit(autocommit);
        }
        return hasil;
    }

    /** Obat non racikan yang divalidasi resep awal: {kode_brng, jml, aturan pakai}; jumlah = bagian paket + bagian kronis. */
    private static List<String[]> obatTervalidasi(Connection koneksi,String noresep,String norawat,String tgl,String jam) throws Exception{
        List<String[]> hasil=new ArrayList<>();
        PreparedStatement ps=null;
        ResultSet rs=null;
        try {
            ps=koneksi.prepareStatement(
                "select obat.kode_brng,sum(obat.jml) as jml,max(obat.aturan) as aturan from ("+
                "select detail_pemberian_obat.kode_brng,detail_pemberian_obat.jml,ifnull((select aturan_pakai.aturan from aturan_pakai where "+
                "aturan_pakai.tgl_perawatan=detail_pemberian_obat.tgl_perawatan and aturan_pakai.jam=detail_pemberian_obat.jam and "+
                "aturan_pakai.no_rawat=detail_pemberian_obat.no_rawat and aturan_pakai.kode_brng=detail_pemberian_obat.kode_brng limit 1),'') as aturan "+
                "from detail_pemberian_obat where detail_pemberian_obat.no_rawat=? and detail_pemberian_obat.tgl_perawatan=? and detail_pemberian_obat.jam=? "+
                "and detail_pemberian_obat.kode_brng not in (select detail_obat_racikan.kode_brng from detail_obat_racikan where detail_obat_racikan.no_rawat=? "+
                "and detail_obat_racikan.tgl_perawatan=? and detail_obat_racikan.jam=?) "+
                "union all select kronis.kode_brng,kronis.jumlah,ifnull(kronis.aturan_pakai,'') from "+ObatKronisPerResep.sumber(noresep,norawat)+" as kronis "+
                ") as obat group by obat.kode_brng having sum(obat.jml)>0 order by obat.kode_brng");
            ps.setString(1,norawat);
            ps.setString(2,tgl);
            ps.setString(3,jam);
            ps.setString(4,norawat);
            ps.setString(5,tgl);
            ps.setString(6,jam);
            rs=ps.executeQuery();
            while(rs.next()){
                String aturan=rs.getString("aturan");
                if(aturan==null||aturan.equals("")){
                    aturan=Sequel.cariIsi("select resep_dokter.aturan_pakai from resep_dokter where resep_dokter.no_resep='"+noresep.replace("'","")+
                        "' and resep_dokter.kode_brng=? limit 1",rs.getString("kode_brng"));
                }
                hasil.add(new String[]{rs.getString("kode_brng"),rs.getString("jml"),aturan==null?"":aturan});
            }
        } finally {
            tutup(rs,ps);
        }
        return hasil;
    }

    /** Simpan resep_obat iterasi (Belum Terlayani) dengan nomor yyyyMMdd + 4 digit sesuai tanggal resep. */
    private static String simpanResep(Connection koneksi,String tglresep,String jam,String norawat,String kddokter,String alergi) throws Exception{
        String awalan=tglresep.replace("-","");
        int urut=Sequel.cariInteger("select ifnull(max(convert(right(resep_obat.no_resep,4),signed)),0) from resep_obat where resep_obat.tgl_peresepan=?",tglresep);
        for(int coba=1;coba<=20;coba++){
            String noresep=awalan+String.format("%04d",urut+coba);
            if(Sequel.cariInteger("select count(*) from resep_obat where resep_obat.no_resep=?",noresep)==0){
                jalankan(koneksi,"insert into resep_obat(no_resep,tgl_perawatan,jam,no_rawat,kd_dokter,tgl_peresepan,jam_peresepan,status,tgl_penyerahan,jam_penyerahan,alergi) "+
                    "values(?,'0000-00-00','00:00:00',?,?,?,?,'ralan','0000-00-00','00:00:00',?)",noresep,norawat,kddokter,tglresep,jam,alergi);
                return noresep;
            }
        }
        throw new Exception("Nomor resep tanggal "+tglresep+" tidak tersedia");
    }

    /** Cetak Bukti Antrian Iterasi Obat (laporan yang sama dengan form Permintaan Iterasi Resep). */
    public static void cetakBukti(String noresep){
        Map<String, Object> param = new HashMap<>();
        param.put("namars",akses.getnamars());
        param.put("alamatrs",akses.getalamatrs());
        param.put("kotars",akses.getkabupatenrs());
        param.put("propinsirs",akses.getpropinsirs());
        param.put("kontakrs",akses.getkontakrs());
        param.put("emailrs",akses.getemailrs());
        param.put("logo",Sequel.cariGambar("select setting.logo from setting"));
        new validasi().MyReportqry("rptBuktiAntrianIterasiObat.jasper","report","::[ Bukti Antrian Iterasi Obat ]::",
            "select reg_periksa.no_rawat,resep_obat.tgl_peresepan,resep_obat.no_resep,pasien.no_tlp,"+
            "dokter.nm_dokter,reg_periksa.no_rkm_medis,pasien.nm_pasien,pasien.jk,pasien.umur as umur,reg_periksa.almt_pj,"+
            "penjab.png_jawab,permintaan_resep_iterasi_bpjs.status_iter from reg_periksa inner join dokter on reg_periksa.kd_dokter=dokter.kd_dokter "+
            "inner join pasien on reg_periksa.no_rkm_medis=pasien.no_rkm_medis "+
            "inner join penjab on reg_periksa.kd_pj=penjab.kd_pj "+
            "inner join resep_obat on reg_periksa.no_rawat=resep_obat.no_rawat "+
            "inner join "+ResepIterasiBPJS.DAFTAR+" as permintaan_resep_iterasi_bpjs on permintaan_resep_iterasi_bpjs.no_resep=resep_obat.no_resep "+
            "where resep_obat.no_resep='"+noresep.replace("'","")+"'",param);
    }

    /** Resep awal ini sudah punya resep iterasi (otomatis atau dari form Permintaan Iterasi Resep). */
    public static boolean sudahAda(String noresepawal){
        return Sequel.cariInteger("select count(*) from "+ResepIterasiBPJS.DAFTAR+" as iterasi where iterasi.no_resep_awal=?",noresepawal)>0;
    }

    /**
     * Salin resep iterasi otomatis ke permintaan_resep_iterasi_bpjs agar fitur Apotek Online BPJS bawaan (Daftar Permintaan
     * Resep Iterasi, Daftar Resep Apotek) ikut melihatnya. Hanya bila resep awal sudah ada di bridging_resep_apotek_bpjs.
     */
    public static void salinKeBpjs(String noresepawal){
        if(Sequel.cariInteger("select count(*) from bridging_resep_apotek_bpjs where bridging_resep_apotek_bpjs.no_resep=?",noresepawal)==0){
            return;
        }
        try {
            jalankan(koneksiDB.condb(),"insert ignore into permintaan_resep_iterasi_bpjs(no_resep_awal,no_resep,status_iter) "+
                "select resep_obat_iterasi.no_resep_awal,resep_obat_iterasi.no_resep,resep_obat_iterasi.status_iter from side_db.resep_obat_iterasi "+
                "inner join resep_obat on resep_obat.no_resep=resep_obat_iterasi.no_resep where resep_obat_iterasi.no_resep_awal=?",noresepawal);
        } catch (Exception e) {
            System.out.println("Notifikasi Salin Resep Iterasi BPJS : "+e);
        }
    }

    private static void jalankan(Connection koneksi,String sql,String... nilai) throws Exception{
        PreparedStatement ps=null;
        try {
            ps=koneksi.prepareStatement(sql);
            for(int i=0;i<nilai.length;i++){
                ps.setString(i+1,nilai[i]);
            }
            ps.executeUpdate();
        } finally {
            tutup(null,ps);
        }
    }

    private static void tutup(ResultSet rs,PreparedStatement ps){
        try {
            if(rs!=null){
                rs.close();
            }
            if(ps!=null){
                ps.close();
            }
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
        }
    }
}
