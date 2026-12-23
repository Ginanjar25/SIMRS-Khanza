package modif;

import fungsi.akses;
import fungsi.koneksiDB;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

/**
 * Otorisasi supervisor/IT agar satu No.Rawat boleh dilanjutkan walau Encounter SATUSEHAT gagal terbit.
 * Tabel : otorisator_encounter_satusehat (siapa yang boleh memberi otorisasi) dan
 * otorisasi_encounter_satusehat (permintaan dan catatan otorisasi), DDL di docs/dev/ddl-otorisasi-encounter.sql.
 * Bila tabel belum dibuat, fitur tidak aktif dan alur lama (dikunci) tetap berjalan.
 */
public class OtorisasiEncounter {
    /** Izin satu No.Rawat dilanjutkan walau Encounter gagal. */
    public static final String ENCOUNTER="ENCOUNTER";
    /** Izin satu pasien (No.RM) dilanjutkan hari ini walau IHS belum terbit; berlaku juga untuk gerbang Encounter pasien itu. */
    public static final String IHS_PASIEN="IHS_PASIEN";
    private static boolean tabelAda=true;
    private final Connection koneksi=koneksiDB.condb();

    /** Satu baris permintaan/otorisasi. */
    public static class Permintaan {
        public int id;
        public String jenis=ENCOUNTER,noRm="";
        public String noRawat="",nmPasien="",status="",alasan="",pesanGagal="",dimintaOleh="",waktuDiminta="",
                      idOtorisator="",waktuOtorisasi="",catatan="";
    }

    /**
     * @return true bila No.Rawat sudah punya otorisasi AKTIF, atau pasiennya punya izin IHS_PASIEN AKTIF hari ini.
     */
    public boolean sudahDiotorisasi(String noRawat){
        if(!tabelAda){
            return false;
        }
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select count(*) from otorisasi_encounter_satusehat o where o.status='AKTIF' and ("
                +"(o.jenis='ENCOUNTER' and o.no_rawat=?) or (o.jenis='IHS_PASIEN' and date(o.waktu_diminta)=curdate() and "
                +"o.no_rkm_medis=(select reg_periksa.no_rkm_medis from reg_periksa where reg_periksa.no_rawat=?)))")){
            ps.setString(1,noRawat);
            ps.setString(2,noRawat);
            try(ResultSet rs=ps.executeQuery()){
                return rs.next()&&rs.getInt(1)>0;
            }
        }catch(Exception e){
            gagal(e);
            return false;
        }
    }

    /**
     * @return true bila pasien dari No.Rawat ini punya izin IHS_PASIEN AKTIF hari ini. Encounter pasti gagal tanpa IHS,
     * jadi pengiriman Encounter dilewati sama sekali (tanpa menunggu dan tanpa mencoba).
     */
    public boolean izinIhsUntukRawat(String noRawat){
        if(!tabelAda){
            return false;
        }
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select count(*) from otorisasi_encounter_satusehat o where o.jenis='IHS_PASIEN' and o.status='AKTIF' and date(o.waktu_diminta)=curdate() "
                +"and o.no_rkm_medis=(select reg_periksa.no_rkm_medis from reg_periksa where reg_periksa.no_rawat=?)")){
            ps.setString(1,noRawat);
            try(ResultSet rs=ps.executeQuery()){
                return rs.next()&&rs.getInt(1)>0;
            }
        }catch(Exception e){
            gagal(e);
            return false;
        }
    }

    /** @return true bila pasien punya izin IHS_PASIEN AKTIF hari ini (boleh didaftarkan walau IHS belum terbit). */
    public boolean sudahDiotorisasiPasien(String noRm){
        if(!tabelAda){
            return false;
        }
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select count(*) from otorisasi_encounter_satusehat where jenis='IHS_PASIEN' and status='AKTIF' and no_rkm_medis=? and date(waktu_diminta)=curdate()")){
            ps.setString(1,noRm);
            try(ResultSet rs=ps.executeQuery()){
                return rs.next()&&rs.getInt(1)>0;
            }
        }catch(Exception e){
            gagal(e);
            return false;
        }
    }

    /** @return false bila tabel belum dibuat, otorisasi tidak perlu ditawarkan. */
    public boolean tersedia(){
        return tabelAda;
    }

    /** @return SUPERVISOR atau IT bila user terdaftar dan aktif sebagai otorisator, "" bila tidak. */
    public String peran(String idUser){
        if(!tabelAda||idUser==null||idUser.equals("")){
            return "";
        }
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select peran from otorisator_encounter_satusehat where id_user=? and aktif='1'")){
            ps.setString(1,idUser);
            try(ResultSet rs=ps.executeQuery()){
                return rs.next()?rs.getString(1):"";
            }
        }catch(Exception e){
            gagal(e);
            return "";
        }
    }

    /** Mengajukan permintaan (status MENUNGGU). Bila sudah ada yang menunggu untuk No.Rawat ini, tidak dibuat ganda. */
    public boolean ajukan(String noRawat,String alasan,String pesanGagal){
        return ajukan(ENCOUNTER,noRawat,"",alasan,pesanGagal);
    }

    /** Mengajukan permintaan jenis ENCOUNTER (kunci noRawat) atau IHS_PASIEN (kunci noRm, noRawat diisi "-"). */
    public boolean ajukan(String jenis,String noRawat,String noRm,String alasan,String pesanGagal){
        Permintaan ada=terakhir(jenis,noRawat,noRm);
        if((ada!=null)&&ada.status.equals("MENUNGGU")){
            return true;
        }
        try(PreparedStatement ps=koneksi.prepareStatement(
                "insert into otorisasi_encounter_satusehat(no_rawat,jenis,no_rkm_medis,diminta_oleh,alasan,pesan_gagal,status) values(?,?,?,?,?,?,'MENUNGGU')")){
            ps.setString(1,noRawat);
            ps.setString(2,jenis);
            ps.setString(3,noRm.equals("")?null:noRm);
            ps.setString(4,akses.getkode());
            ps.setString(5,potong(alasan,255));
            ps.setString(6,potong(pesanGagal,255));
            ps.executeUpdate();
            System.out.println("OtorisasiEncounter: "+jenis+" no_rawat="+noRawat+" rm="+noRm+" diajukan oleh "+akses.getkode());
            return true;
        }catch(Exception e){
            gagal(e);
            return false;
        }
    }

    /** Menyetujui/menolak permintaan. @return false bila sudah diputuskan orang lain atau gagal. */
    public boolean putuskan(int id,boolean setuju,String idOtorisator,String peran,String catatan){
        try(PreparedStatement ps=koneksi.prepareStatement(
                "update otorisasi_encounter_satusehat set status=?,id_otorisator=?,peran=?,catatan_otorisator=?,waktu_otorisasi=now() where id=? and status='MENUNGGU'")){
            ps.setString(1,setuju?"AKTIF":"DITOLAK");
            ps.setString(2,idOtorisator);
            ps.setString(3,peran);
            ps.setString(4,potong(catatan,255));
            ps.setInt(5,id);
            boolean berhasil=ps.executeUpdate()>0;
            if(berhasil){
                System.out.println("OtorisasiEncounter: permintaan "+id+(setuju?" DISETUJUI ":" DITOLAK ")+peran+" "+idOtorisator);
            }
            return berhasil;
        }catch(Exception e){
            gagal(e);
            return false;
        }
    }

    /** Mengubah keputusan yang sudah ada (status AKTIF/DITOLAK/DICABUT). Catatan kosong = catatan lama dipertahankan. */
    public boolean ubahKeputusan(int id,String statusBaru,String idOtorisator,String peran,String catatan){
        try(PreparedStatement ps=koneksi.prepareStatement(
                "update otorisasi_encounter_satusehat set status=?,id_otorisator=?,peran=?,catatan_otorisator=if(?='',catatan_otorisator,?),waktu_otorisasi=now() where id=?")){
            String bersih=potong(catatan,255);
            ps.setString(1,statusBaru);
            ps.setString(2,idOtorisator);
            ps.setString(3,peran);
            ps.setString(4,bersih);
            ps.setString(5,bersih);
            ps.setInt(6,id);
            boolean berhasil=ps.executeUpdate()>0;
            if(berhasil){
                System.out.println("OtorisasiEncounter: permintaan "+id+" DIUBAH menjadi "+statusBaru+" oleh "+peran+" "+idOtorisator);
            }
            return berhasil;
        }catch(Exception e){
            gagal(e);
            return false;
        }
    }

    /** Menghapus satu baris permintaan/otorisasi. Dicatat di log aplikasi karena baris tidak bisa dipulihkan. */
    public boolean hapus(Permintaan p,String oleh){
        try(PreparedStatement ps=koneksi.prepareStatement("delete from otorisasi_encounter_satusehat where id=?")){
            ps.setInt(1,p.id);
            boolean berhasil=ps.executeUpdate()>0;
            if(berhasil){
                System.out.println("OtorisasiEncounter: permintaan "+p.id+" DIHAPUS oleh "+oleh+" (jenis="+p.jenis+" no_rawat="+p.noRawat+" rm="+p.noRm
                        +" status="+p.status+" diminta="+p.dimintaOleh+" otorisator="+p.idOtorisator+" alasan="+p.alasan+")");
            }
            return berhasil;
        }catch(Exception e){
            gagal(e);
            return false;
        }
    }

    /** Permintaan jenis ENCOUNTER terbaru untuk No.Rawat, null bila belum ada. */
    public Permintaan terakhir(String noRawat){
        return terakhir(ENCOUNTER,noRawat,"");
    }

    /** Permintaan terbaru : ENCOUNTER per No.Rawat, IHS_PASIEN per No.RM untuk hari ini. Null bila belum ada. */
    public Permintaan terakhir(String jenis,String noRawat,String noRm){
        if(!tabelAda){
            return null;
        }
        List<Permintaan> hasil=jenis.equals(IHS_PASIEN)
                ?baca("where o.jenis='IHS_PASIEN' and o.no_rkm_medis=? and date(o.waktu_diminta)=curdate() order by o.id desc limit 1",noRm)
                :baca("where o.jenis='ENCOUNTER' and o.no_rawat=? order by o.id desc limit 1",noRawat);
        return hasil.isEmpty()?null:hasil.get(0);
    }

    /** Permintaan yang menunggu keputusan, terlama di atas. */
    public List<Permintaan> menunggu(){
        return baca("where o.status='MENUNGGU' order by o.id",null);
    }

    /** Permintaan yang sudah diputuskan hari ini, terbaru di atas. */
    public List<Permintaan> riwayatHariIni(){
        return baca("where o.status<>'MENUNGGU' and date(ifnull(o.waktu_otorisasi,o.waktu_diminta))=curdate() order by o.id desc limit 200",null);
    }

    /** Jumlah permintaan menunggu, -1 bila gagal dibaca. */
    public int jumlahMenunggu(){
        if(!tabelAda){
            return -1;
        }
        try(PreparedStatement ps=koneksi.prepareStatement("select count(*) from otorisasi_encounter_satusehat where status='MENUNGGU'");
                ResultSet rs=ps.executeQuery()){
            return rs.next()?rs.getInt(1):0;
        }catch(Exception e){
            gagal(e);
            return -1;
        }
    }

    private List<Permintaan> baca(String kondisi,String parameter){
        List<Permintaan> daftar=new ArrayList<>();
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select o.id,o.no_rawat,o.jenis,ifnull(o.no_rkm_medis,'') as no_rkm_medis,ifnull(pasien.nm_pasien,'') as nm_pasien,o.status,o.alasan,ifnull(o.pesan_gagal,'') as pesan_gagal,"
                +"ifnull(o.diminta_oleh,'') as diminta_oleh,o.waktu_diminta,ifnull(o.id_otorisator,'') as id_otorisator,"
                +"ifnull(o.waktu_otorisasi,'') as waktu_otorisasi,ifnull(o.catatan_otorisator,'') as catatan "
                +"from otorisasi_encounter_satusehat o left join reg_periksa on reg_periksa.no_rawat=o.no_rawat "
                +"left join pasien on pasien.no_rkm_medis=ifnull(o.no_rkm_medis,reg_periksa.no_rkm_medis) "+kondisi)){
            if(parameter!=null){
                ps.setString(1,parameter);
            }
            try(ResultSet rs=ps.executeQuery()){
                while(rs.next()){
                    Permintaan p=new Permintaan();
                    p.id=rs.getInt("id");
                    p.noRawat=rs.getString("no_rawat");
                    p.jenis=rs.getString("jenis");
                    p.noRm=rs.getString("no_rkm_medis");
                    p.nmPasien=rs.getString("nm_pasien");
                    p.status=rs.getString("status");
                    p.alasan=rs.getString("alasan");
                    p.pesanGagal=rs.getString("pesan_gagal");
                    p.dimintaOleh=rs.getString("diminta_oleh");
                    p.waktuDiminta=rs.getString("waktu_diminta");
                    p.idOtorisator=rs.getString("id_otorisator");
                    p.waktuOtorisasi=rs.getString("waktu_otorisasi");
                    p.catatan=rs.getString("catatan");
                    daftar.add(p);
                }
            }
        }catch(Exception e){
            gagal(e);
        }
        return daftar;
    }

    private static String potong(String teks,int maks){
        String bersih=teks==null?"":teks.replace('\n',' ').trim();
        return bersih.length()>maks?bersih.substring(0,maks):bersih;
    }

    private static void gagal(Exception e){
        if(String.valueOf(e.getMessage()).contains("doesn't exist")){
            tabelAda=false;
            System.out.println("OtorisasiEncounter: tabel otorisasi belum dibuat, fitur otorisasi tidak dipakai.");
        }else{
            System.out.println("Notifikasi : "+e);
        }
    }
}
