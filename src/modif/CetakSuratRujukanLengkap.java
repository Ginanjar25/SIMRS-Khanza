package modif;

import fungsi.akses;
import fungsi.koneksiDB;
import fungsi.sekuel;
import java.awt.Image;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import javax.swing.JOptionPane;
import net.sf.jasperreports.engine.JREmptyDataSource;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.view.JasperViewer;

/**
 * Surat pengantar rujukan beserta data medis (resume klinis) pasien untuk uji coba RBKP,
 * mengikuti contoh format rujukan. Memakai report/rptSuratRujukanLengkap.jasper.
 * Isian yang datanya tidak ada di SIMRS dicetak titik-titik untuk diisi tangan.
 */
public class CetakSuratRujukanLengkap {
    private static final String KOSONG="..................................................";
    private final Connection koneksi=koneksiDB.condb();
    private final sekuel Sequel=new sekuel();
    private PreparedStatement ps;
    private ResultSet rs;

    /** Menampilkan surat untuk satu nomor rujukan VClaim. */
    public void cetak(String norujukan){
        try {
            Map<String,Object> param=isi(norujukan);
            if(param==null){
                JOptionPane.showMessageDialog(null,"Maaf, data rujukan "+norujukan+" tidak ditemukan...!!!!");
                return;
            }
            JasperViewer viewer=new JasperViewer(JasperFillManager.fillReport("./report/rptSuratRujukanLengkap.jasper",param,new JREmptyDataSource()),false);
            viewer.setTitle("::[ Surat Rujukan Lengkap ]::");
            viewer.setLocationRelativeTo(null);
            viewer.setVisible(true);
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
            JOptionPane.showMessageDialog(null,"Surat rujukan tidak bisa ditampilkan : "+e);
        }
    }

    /** Mengumpulkan isian surat. null bila nomor rujukan tidak ditemukan. */
    public Map<String,Object> isi(String norujukan){
        List<Map<String,String>> rujukan=baris(
            "select s.no_rawat,s.no_sep,s.nomr,s.no_kartu,s.nmdpdjp,p.nm_pasien,p.jk,p.tgl_lahir,"+
            "concat_ws(', ',nullif(p.alamat,''),kelurahan.nm_kel,kecamatan.nm_kec,kabupaten.nm_kab) as alamat,"+
            "r.tglRujukan,r.ppkDirujuk,r.nm_ppkDirujuk,r.diagRujukan,r.nama_diagRujukan,r.catatan,"+
            "ss.no_rujukan_satusehat,ss.kriteria_rujukan "+
            "from bridging_rujukan_bpjs r inner join bridging_sep s on s.no_sep=r.no_sep "+
            "inner join pasien p on p.no_rkm_medis=s.nomr "+
            "left join kelurahan on kelurahan.kd_kel=p.kd_kel left join kecamatan on kecamatan.kd_kec=p.kd_kec "+
            "left join kabupaten on kabupaten.kd_kab=p.kd_kab "+
            "left join bridging_rujukan_bpjs_satusehat ss on ss.no_rujukan=r.no_rujukan "+
            "where r.no_rujukan=?",norujukan);
        if(rujukan.isEmpty()){
            return null;
        }
        Map<String,String> data=rujukan.get(0);
        String norawat=data.get("no_rawat"),tanggal=data.get("tglRujukan");
        Map<String,Object> param=new HashMap<>();
        param.put("nossr",titik(data.get("no_rujukan_satusehat")));
        param.put("nobpjs",norujukan+"  (SEP "+data.get("no_sep")+")");
        param.put("tanggal",tanggalIndonesia(tanggal));
        param.put("namars",akses.getnamars());
        param.put("koders",titik(Sequel.cariIsi("select setting.kode_ppk from setting")));
        param.put("alamatrs",akses.getalamatrs()+", "+akses.getkabupatenrs()+", "+akses.getpropinsirs());
        param.put("kotars",akses.getkabupatenrs());
        param.put("kontakrs",akses.getkontakrs());
        param.put("emailrs",akses.getemailrs());
        param.put("logo",gambar("logo from setting"));
        param.put("logobpjs",gambar("bpjs from gambar"));
        param.put("namatujuan",titik(data.get("nm_ppkDirujuk")));
        param.put("kodetujuan",titik(data.get("ppkDirujuk")));
        param.put("alamattujuan",KOSONG);
        param.put("nama",data.get("nm_pasien"));
        param.put("norm",data.get("nomr"));
        param.put("nokartu",titik(data.get("no_kartu")));
        param.put("umur",umur(data.get("tgl_lahir"),tanggal));
        param.put("alamat",titik(data.get("alamat")));
        param.put("jk",data.get("jk").equals("L")?"Laki-laki":"Perempuan");
        String diagnosa=titik(gabung(" - ",data.get("diagRujukan"),data.get("nama_diagRujukan")));
        param.put("diagnosa",diagnosa);
        param.put("dpjp",titik(data.get("nmdpdjp")));
        String kriteria=RujukanSatuSehatVClaim.teksKriteria(data.get("kriteria_rujukan"));
        param.put("alasan",titik(gabung("\n",kriteria.equals("")?"":"Kriteria : "+kriteria,data.get("catatan"))));
        klinis(norawat,tanggal,param);
        param.put("penunjang",titik(penunjang(norawat,tanggal)));
        param.put("terapi",titik(terapi(norawat,tanggal)));
        param.put("tindakan",titik(tindakan(norawat,tanggal)));
        return param;
    }

    /** Logo untuk kop, dibaca jadi gambar karena dipakai di dua halaman. null bila tidak ada. */
    private Image gambar(String sumber){
        try {
            return ImageIO.read(Sequel.cariGambar("select "+sumber));
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
            return null;
        }
    }

    /**
     * Keluhan, pemeriksaan fisik, tanda vital dan alergi. Sumber dibaca dari asesmen IGD lalu SOAP ralan/ranap
     * urut waktu, sehingga nilai terisi yang paling baru yang dipakai.
     */
    private void klinis(String norawat,String tanggal,Map<String,Object> param){
        Map<String,String> akhir=new HashMap<>();
        List<Map<String,String>> daftar=baris(
            "select keluhan_utama as keluhan,keadaan,kesadaran,gcs,td as tensi,nadi,suhu as suhu_tubuh,rr as respirasi,"+
            "spo as spo2,ket_fisik as pemeriksaan,alergi from penilaian_medis_igd where no_rawat=?",norawat);
        String kolom="tgl_perawatan,jam_rawat,keluhan,pemeriksaan,kesadaran,gcs,tensi,nadi,suhu_tubuh,respirasi,spo2,alergi";
        daftar.addAll(baris(
            "select "+kolom+" from pemeriksaan_ralan where no_rawat=? and tgl_perawatan<=? union all "+
            "select "+kolom+" from pemeriksaan_ranap where no_rawat=? and tgl_perawatan<=? "+
            "order by tgl_perawatan,jam_rawat",norawat,tanggal,norawat,tanggal));
        for(Map<String,String> baris:daftar){
            for(Map.Entry<String,String> nilai:baris.entrySet()){
                if(!nilai.getValue().trim().equals("")&&!nilai.getValue().trim().equals("-")){
                    akhir.put(nilai.getKey(),nilai.getValue().trim());
                }
            }
        }
        param.put("keluhan",titik(akhir.get("keluhan")));
        param.put("keadaan",titik(akhir.get("keadaan")));
        param.put("kesadaran",titik(akhir.get("kesadaran"))+"   GCS : "+titik(akhir.get("gcs"),"........"));
        param.put("vital","TD : "+titik(akhir.get("tensi"),"........")+" mmHg    Nadi : "+titik(akhir.get("nadi"),"........")+
            " x/menit    Suhu : "+titik(akhir.get("suhu_tubuh"),"........")+" C    Frek. Nafas : "+titik(akhir.get("respirasi"),"........")+
            " x/menit    SpO2 : "+titik(akhir.get("spo2"),"........")+" %");
        param.put("kelainan",titik(akhir.get("pemeriksaan")));
        param.put("alergi",titik(akhir.get("alergi")));
    }

    /** Hasil laboratorium dan radiologi sampai tanggal rujukan. */
    private String penunjang(String norawat,String tanggal){
        List<String> hasil=new ArrayList<>();
        Map<String,List<String>> lab=new java.util.LinkedHashMap<>();
        for(Map<String,String> baris:baris(
                "select d.tgl_periksa,t.Pemeriksaan,d.nilai,t.satuan from detail_periksa_lab d "+
                "inner join template_laboratorium t on t.id_template=d.id_template "+
                "where d.no_rawat=? and d.tgl_periksa<=? order by d.tgl_periksa,d.jam,t.urut",norawat,tanggal)){
            lab.computeIfAbsent(baris.get("tgl_periksa"),kunci->new ArrayList<>())
               .add((baris.get("Pemeriksaan").trim()+" "+baris.get("nilai").trim()+" "+baris.get("satuan").trim()).trim());
        }
        for(Map.Entry<String,List<String>> perTanggal:lab.entrySet()){
            hasil.add("Laboratorium "+tanggalIndonesia(perTanggal.getKey())+" : "+String.join("; ",perTanggal.getValue()));
        }
        for(Map<String,String> baris:baris(
                "select tgl_periksa,hasil from hasil_radiologi where no_rawat=? and tgl_periksa<=? order by tgl_periksa,jam",norawat,tanggal)){
            hasil.add("Radiologi "+tanggalIndonesia(baris.get("tgl_periksa"))+" : "+baris.get("hasil").trim());
        }
        return String.join("\n",hasil);
    }

    /** Obat yang sudah diberikan sampai tanggal rujukan. */
    private String terapi(String norawat,String tanggal){
        List<String> hasil=new ArrayList<>();
        for(Map<String,String> baris:baris(
                "select b.nama_brng,round(sum(d.jml),2) as jumlah from detail_pemberian_obat d "+
                "inner join databarang b on b.kode_brng=d.kode_brng where d.no_rawat=? and d.tgl_perawatan<=? "+
                "group by d.kode_brng,b.nama_brng order by b.nama_brng",norawat,tanggal)){
            hasil.add(baris.get("nama_brng")+" ("+baris.get("jumlah").replaceAll("\\.0+$","")+")");
        }
        return String.join("; ",hasil);
    }

    /** Tindakan dokter dan prosedur ICD-9 sampai tanggal rujukan. */
    private String tindakan(String norawat,String tanggal){
        Set<String> hasil=new LinkedHashSet<>();
        for(String tabel:new String[]{"rawat_jl_dr","rawat_jl_drpr","rawat_inap_dr","rawat_inap_drpr"}){
            String master=tabel.startsWith("rawat_jl")?"jns_perawatan":"jns_perawatan_inap";
            for(Map<String,String> baris:baris(
                    "select m.nm_perawatan from "+tabel+" t inner join "+master+" m on m.kd_jenis_prw=t.kd_jenis_prw "+
                    "where t.no_rawat=? and t.tgl_perawatan<=? order by t.tgl_perawatan,t.jam_rawat",norawat,tanggal)){
                hasil.add(baris.get("nm_perawatan"));
            }
        }
        for(Map<String,String> baris:baris(
                "select concat(p.kode,' ',i.deskripsi_panjang) as prosedur from prosedur_pasien p inner join icd9 i on i.kode=p.kode "+
                "where p.no_rawat=? order by p.prioritas",norawat)){
            hasil.add(baris.get("prosedur"));
        }
        return String.join("; ",hasil);
    }

    private List<Map<String,String>> baris(String sql,String... isian){
        List<Map<String,String>> hasil=new ArrayList<>();
        try {
            ps=koneksi.prepareStatement(sql);
            try {
                for(int i=0;i<isian.length;i++){
                    ps.setString(i+1,isian[i]);
                }
                rs=ps.executeQuery();
                while(rs.next()){
                    Map<String,String> baris=new HashMap<>();
                    for(int i=1;i<=rs.getMetaData().getColumnCount();i++){
                        String nilai=rs.getString(i);
                        baris.put(rs.getMetaData().getColumnLabel(i),nilai==null?"":nilai);
                    }
                    hasil.add(baris);
                }
            } catch (Exception e) {
                System.out.println("Notifikasi : "+e);
            } finally{
                if(rs!=null){
                    rs.close();
                }
                if(ps!=null){
                    ps.close();
                }
            }
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
        }
        return hasil;
    }

    private static String titik(String nilai){
        return titik(nilai,KOSONG);
    }

    private static String titik(String nilai,String pengganti){
        return (nilai==null||nilai.trim().equals("")||nilai.trim().equals("-"))?pengganti:nilai.trim();
    }

    private static String gabung(String pemisah,String a,String b){
        if(a==null||a.trim().equals("")){
            return b==null?"":b.trim();
        }
        return (b==null||b.trim().equals(""))?a.trim():a.trim()+pemisah+b.trim();
    }

    private static String tanggalIndonesia(String tanggal){
        try {
            return new SimpleDateFormat("dd MMMM yyyy",new Locale("id")).format(new SimpleDateFormat("yyyy-MM-dd").parse(tanggal));
        } catch (Exception e) {
            return tanggal;
        }
    }

    /** Umur pada tanggal rujukan : tahun, atau bulan/hari untuk bayi. */
    private static String umur(String lahir,String pada){
        try {
            SimpleDateFormat format=new SimpleDateFormat("yyyy-MM-dd");
            Calendar awal=Calendar.getInstance(),akhir=Calendar.getInstance();
            Date tglLahir=format.parse(lahir),tglRujukan=format.parse(pada);
            awal.setTime(tglLahir);
            akhir.setTime(tglRujukan);
            int bulan=(akhir.get(Calendar.YEAR)-awal.get(Calendar.YEAR))*12+akhir.get(Calendar.MONTH)-awal.get(Calendar.MONTH);
            if(akhir.get(Calendar.DAY_OF_MONTH)<awal.get(Calendar.DAY_OF_MONTH)){
                bulan--;
            }
            if(bulan>=12){
                return (bulan/12)+" tahun";
            }
            if(bulan>0){
                return bulan+" bulan";
            }
            return Math.round((tglRujukan.getTime()-tglLahir.getTime())/86400000.0)+" hari";
        } catch (Exception e) {
            return KOSONG;
        }
    }
}
