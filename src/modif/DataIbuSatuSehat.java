package modif;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

/**
 * Data rekam medis ibu (pasien dengan NIK ibu) untuk mendaftarkan ibu ke SATUSEHAT, supaya nama, tgl lahir dan
 * alamat yang terkirim milik ibu sendiri, bukan diturunkan dari data bayi.
 */
public class DataIbuSatuSehat {
    private final EncounterSatuSehat.PasienBaru ibu=new EncounterSatuSehat.PasienBaru();
    private String[] wilayah;

    /** Dibaca di thread tampilan. @return null bila ibu belum punya rekam medis. */
    public static DataIbuSatuSehat baca(Connection koneksi,String nikIbu){
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select pasien.nm_pasien,ifnull(pasien.tgl_lahir,'') as tgl_lahir,ifnull(pasien.alamat,'') as alamat,"
                +"ifnull(propinsi.nm_prop,'') as nm_prop,ifnull(kabupaten.nm_kab,'') as nm_kab,ifnull(kecamatan.nm_kec,'') as nm_kec,ifnull(kelurahan.nm_kel,'') as nm_kel "
                +"from pasien left join propinsi on propinsi.kd_prop=pasien.kd_prop left join kabupaten on kabupaten.kd_kab=pasien.kd_kab "
                +"left join kecamatan on kecamatan.kd_kec=pasien.kd_kec left join kelurahan on kelurahan.kd_kel=pasien.kd_kel "
                +"where pasien.no_ktp=? and pasien.jk='P' order by pasien.tgl_daftar desc limit 1")){
            ps.setString(1,nikIbu);
            try(ResultSet rs=ps.executeQuery()){
                if(!rs.next()){
                    return null;
                }
                DataIbuSatuSehat data=new DataIbuSatuSehat();
                data.ibu.nama=rs.getString("nm_pasien").trim();
                data.ibu.tglLahir=rs.getString("tgl_lahir");
                data.ibu.alamat=rs.getString("alamat");
                data.wilayah=new String[]{rs.getString("nm_prop"),rs.getString("nm_kab"),rs.getString("nm_kec"),rs.getString("nm_kel")};
                return data;
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
            return null;
        }
    }

    /**
     * Dipanggil di background setelah kode wilayah bayi terisi. Wilayah ibu yang tidak bisa dipetakan
     * memakai wilayah bayi.
     */
    public void pasangKe(EncounterSatuSehat satuSehat,EncounterSatuSehat.PasienBaru bayi){
        try{
            String[] bps=WilayahIyem.kodeBps(wilayah[0],wilayah[1],wilayah[2],wilayah[3]);
            String[] kode=(bps==null)?null:satuSehat.kodeKemendagri(bps);
            if(kode!=null){
                ibu.kdProvinsi=kode[0];
                ibu.kdKota=kode[1];
                ibu.kdKecamatan=kode[2];
                ibu.kdKelurahan=kode[3];
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
        }
        bayi.ibu=ibu;
    }
}
