package modif;

import fungsi.koneksiDB;
import java.awt.Component;
import java.awt.Cursor;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

/**
 * Gerbang IHS pasien untuk form yang mendaftarkan tanpa lampu SATUSEHAT (Booking Registrasi, tombol Regist).
 * Alurnya sama dengan Simpan di Registrasi ({@link IndikatorIHS#bolehSimpan}) : IHS belum siap → Perbaikan IHS
 * dibuka, masih belum siap → ajukan otorisasi dan pasien tidak didaftarkan. Pengecualian juga sama : IGD, bayi
 * belum ber-NIK, SATUSEHAT tidak terhubung, dan pasien yang sudah diotorisasi hari ini. Sakelar mati : selalu boleh.
 */
public final class GerbangIhsPasien {

    private GerbangIhsPasien(){
    }

    /**
     * Dipanggil sebelum registrasi pasien disimpan (dari thread tampilan).
     * @return false bila pasien tidak boleh didaftarkan, alasannya sudah ditampilkan ke petugas.
     */
    public static boolean bolehDaftar(Component induk,String rm,String nmPasien,String kdPoli){
        if(!EncounterTPP.aktif()||rm.trim().equals("")||kdPoli.equals("IGDK")){
            return true;
        }
        rm=rm.trim();
        IhsPasienCache cacheIhs=new IhsPasienCache();
        EncounterTPP encounter=new EncounterTPP();
        String[] pasien=bacaPasien(rm);
        if(pasien==null){
            return true; //gagal memeriksa / pasien tidak ada : tidak boleh menahan pendaftaran
        }
        String nik=pasien[0];
        boolean bayi=pasien[1].equals("1");
        if(!cacheIhs.ihsBerlaku(rm,nik).equals("")){
            return true;
        }
        if(bayi&&!nik.matches("\\d{16}")){
            return true;
        }
        if(EncounterTPP.wnaTanpaNik(nmPasien,nik)){
            return true; //WNA belum punya jalur IHS
        }
        if(encounter.pasienDiotorisasi(rm)){
            return true;
        }
        //IHS belum tersimpan : cek ke SATUSEHAT seperti lampu IHS di Registrasi
        if(nik.matches("\\d{16}")){
            Cursor semula=(induk==null)?null:induk.getCursor();
            try{
                if(induk!=null){
                    induk.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
                }
                String ihs=EncounterTPP.satuSehat().cariIhsPasien(nik);
                cacheIhs.simpan(rm,ihs,nik,"",ihs.equals("")?IhsPasienCache.NO_PAT_IHS:IhsPasienCache.VERIFIED,IhsPasienCache.CARI_NIK);
                if(!ihs.equals("")){
                    return true;
                }
            }catch(Exception e){
                System.out.println("Notifikasi : "+e);
                return true; //SATUSEHAT tidak terhubung : boleh lanjut, sama dengan Registrasi
            }finally{
                if(induk!=null){
                    induk.setCursor(semula);
                }
            }
        }else{
            cacheIhs.simpan(rm,"",nik.equals("-")?"":nik,"",IhsPasienCache.INVALID_NIK,IhsPasienCache.CARI_NIK);
        }
        //IHS belum siap : buka Perbaikan IHS, lalu periksa lagi hasilnya
        DlgQuickFixIHSTPP.buka(induk,rm);
        pasien=bacaPasien(rm);
        if(pasien!=null){
            nik=pasien[0];
            if(!cacheIhs.ihsBerlaku(rm,nik).equals("")||(bayi&&!nik.matches("\\d{16}"))){
                return true;
            }
        }
        String sebab;
        if(!nik.matches("\\d{16}")){
            sebab="NIK pasien kosong atau bukan 16 digit, sehingga IHS tidak bisa terbit.";
        }else{
            sebab="Pasien dengan NIK "+nik+" belum terdaftar di SATUSEHAT (IHS belum terbit).";
        }
        System.out.println("GerbangIhsPasien: registrasi ditahan, IHS belum terbit rm="+rm+" petugas="+fungsi.akses.getkode());
        //petugas mengajukan otorisasi, menunggu persetujuan lalu klik Regist lagi (sama dengan Simpan di Registrasi)
        encounter.mintaOtorisasiIhs(induk,rm,"Pasien "+rm+" "+nmPasien+" belum bisa didaftarkan. "+sebab);
        return false;
    }

    /** @return {nik, "1" bila umur kurang dari 1 tahun}, null bila pasien tidak terbaca. */
    private static String[] bacaPasien(String rm){
        try(PreparedStatement ps=koneksiDB.condb().prepareStatement(
                "select ifnull(no_ktp,''),ifnull(timestampdiff(year,tgl_lahir,curdate()),1) from pasien where no_rkm_medis=?")){
            ps.setString(1,rm);
            try(ResultSet rs=ps.executeQuery()){
                if(!rs.next()){
                    return null;
                }
                return new String[]{rs.getString(1).trim(),rs.getInt(2)<1?"1":"0"};
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
            return null;
        }
    }
}
