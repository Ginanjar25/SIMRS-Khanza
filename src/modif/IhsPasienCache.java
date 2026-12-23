package modif;

import fungsi.akses;
import fungsi.koneksiDB;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

/**
 * Cache IHS pasien SATUSEHAT di tabel pasien_satusehat_ihs, untuk semua pasien yang pernah dicek.
 * Kolom sumber menandai asal IHS : CARI_NIK = ditemukan lewat pencarian NIK,
 * DAFTAR_RS = didaftarkan RS ini lewat POST /Patient (mis. bayi dengan NIK ibu).
 * Dipanggil dari EDT karena koneksi database dipakai bersama. Bila tabel belum dibuat, cache diam saja.
 */
public class IhsPasienCache {
    public static final String VERIFIED="VERIFIED",NO_PAT_IHS="NO_PAT_IHS",BAYI_NIK_IBU="BAYI_NIK_IBU",INVALID_NIK="INVALID_NIK",
                               CARI_NIK="CARI_NIK",DAFTAR_RS="DAFTAR_RS";
    //diset false saat tabel ternyata belum ada, supaya tidak mencoba (dan mencetak error) terus-menerus
    private static volatile boolean tabelAda=true;
    private final Connection koneksi=koneksiDB.condb();

    public static class Baris {
        public String ihs="",nik="",nikIbu="",status="",sumber="";
    }

    /** @return baris cache pasien, null bila belum ada. */
    public Baris baca(String noRm){
        if(!tabelAda){
            return null;
        }
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select ifnull(ihs_number,''),ifnull(nik,''),ifnull(nik_ibu,''),status_verifikasi,sumber from pasien_satusehat_ihs where no_rkm_medis=?")){
            ps.setString(1,noRm);
            try(ResultSet rs=ps.executeQuery()){
                if(rs.next()){
                    Baris b=new Baris();
                    b.ihs=rs.getString(1);
                    b.nik=rs.getString(2);
                    b.nikIbu=rs.getString(3);
                    b.status=rs.getString(4);
                    b.sumber=rs.getString(5);
                    return b;
                }
            }
        }catch(Exception e){
            gagal(e);
        }
        return null;
    }

    /**
     * IHS tersimpan yang masih berlaku untuk NIK pasien sekarang, kosong bila tidak ada.
     * VERIFIED berlaku selama NIK pasien tidak berubah, BAYI_NIK_IBU selama pasien belum punya NIK sendiri.
     */
    public String ihsBerlaku(String noRm,String nikSekarang){
        Baris b=baca(noRm);
        if((b==null)||b.ihs.equals("")){
            return "";
        }
        nikSekarang=nikSekarang.trim();
        if(b.status.equals(VERIFIED)&&b.nik.equals(nikSekarang)){
            return b.ihs;
        }else if(b.status.equals(BAYI_NIK_IBU)&&!nikSekarang.matches("\\d{16}")){
            return b.ihs;
        }
        return "";
    }

    /**
     * Menyimpan hasil cek/daftar IHS. Tidak menulis bila isinya sama. Penanda DAFTAR_RS tidak hilang saat IHS
     * yang sama kemudian ditemukan lewat pencarian, dan data bayi BAYI_NIK_IBU tidak ditimpa INVALID_NIK.
     */
    public void simpan(String noRm,String ihs,String nik,String nikIbu,String status,String sumber){
        if(!tabelAda){
            return;
        }
        if(ihs.length()>32){
            //kolom ihs_number varchar(32); IHS asli pendek, nilai sepanjang ini bukan IHS
            System.out.println("IhsPasienCache: nilai IHS pasien "+noRm+" tidak wajar ("+ihs.length()+" karakter), tidak disimpan : "+ihs);
            return;
        }
        Baris lama=baca(noRm);
        if(lama!=null){
            if(status.equals(INVALID_NIK)&&lama.status.equals(BAYI_NIK_IBU)){
                return;
            }
            if(lama.ihs.equals(ihs)&&lama.nik.equals(nik)&&lama.status.equals(status)
                    &&(nikIbu.equals("")||lama.nikIbu.equals(nikIbu))&&(lama.sumber.equals(sumber)||lama.sumber.equals(DAFTAR_RS))){
                return;
            }
        }
        //sumber dihitung lebih dulu, karena setelah ihs_number diubah nilainya sudah yang baru
        try(PreparedStatement ps=koneksi.prepareStatement(
                "insert into pasien_satusehat_ihs(no_rkm_medis,ihs_number,nik,nik_ibu,status_verifikasi,sumber,user_update) values(?,?,?,?,?,?,?) "
                +"on duplicate key update sumber=if(sumber='DAFTAR_RS' and ihs_number<=>values(ihs_number),'DAFTAR_RS',values(sumber)),"
                +"ihs_number=values(ihs_number),nik=values(nik),nik_ibu=ifnull(values(nik_ibu),nik_ibu),"
                +"status_verifikasi=values(status_verifikasi),user_update=values(user_update)")){
            ps.setString(1,noRm);
            ps.setString(2,ihs.equals("")?null:ihs);
            ps.setString(3,nik.equals("")?null:nik);
            ps.setString(4,nikIbu.equals("")?null:nikIbu);
            ps.setString(5,status);
            ps.setString(6,sumber);
            ps.setString(7,akses.getkode());
            ps.executeUpdate();
        }catch(Exception e){
            gagal(e);
        }
    }

    private static void gagal(Exception e){
        if(String.valueOf(e.getMessage()).contains("doesn't exist")){
            tabelAda=false;
            System.out.println("IndikatorIHS: tabel pasien_satusehat_ihs belum dibuat, cache IHS tidak dipakai.");
        }else{
            System.out.println("Notifikasi : "+e);
        }
    }

    /** Untuk Tab Bayi : simpan wajib berhasil, jadi kegagalan dilempar ke pemanggil. */
    public void simpanBayi(String noRm,String ihs,String nikIbu,boolean didaftarkanRs) throws Exception {
        try(PreparedStatement ps=koneksi.prepareStatement(
                "insert into pasien_satusehat_ihs(no_rkm_medis,ihs_number,nik,nik_ibu,status_verifikasi,sumber,user_update) values(?,?,null,?,'BAYI_NIK_IBU',?,?) "
                +"on duplicate key update sumber=if(sumber='DAFTAR_RS' and ihs_number<=>values(ihs_number),'DAFTAR_RS',values(sumber)),"
                +"ihs_number=values(ihs_number),nik=null,nik_ibu=values(nik_ibu),status_verifikasi='BAYI_NIK_IBU',user_update=values(user_update)")){
            ps.setString(1,noRm);
            ps.setString(2,ihs);
            ps.setString(3,nikIbu);
            ps.setString(4,didaftarkanRs?DAFTAR_RS:CARI_NIK);
            ps.setString(5,akses.getkode());
            ps.executeUpdate();
            tabelAda=true;
        }
    }
}
