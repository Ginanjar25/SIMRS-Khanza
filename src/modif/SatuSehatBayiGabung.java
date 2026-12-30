package modif;

import fungsi.akses;
import fungsi.koneksiDB;
import java.awt.Component;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JOptionPane;
import javax.swing.SwingWorker;

/**
 * IHS dan Encounter SATUSEHAT bayi dari Ranap Gabung Ibu & Bayi (simrskhanza.DlgRanapGabung), dipanggil setelah Simpan.
 * Berjalan di latar, Simpan Ranap Gabung tidak ditahan :
 *  1. IHS bayi : dipakai dari cache pasien_satusehat_ihs, atau dicari/didaftarkan ke SATUSEHAT dengan NIK ibu
 *     (sama dengan tab Bayi di Perbaikan IHS).
 *  2. Encounter rawat inap (kelas IMP) : dokter DPJP ranap, lokasi kamar (lihat EncounterTPP.lengkapiBayiGabung).
 * Bila IHS gagal : Perbaikan IHS (tab Bayi) dibuka, bila masih gagal petugas bisa mengajukan otorisasi.
 * Bila Encounter gagal : petugas bisa mengajukan otorisasi. Otorisasi berjenis ENCOUNTER dengan No.Rawat bayi, sehingga
 * bisa dikirim ulang dari Tindak Lanjut Otorisasi. Bayi kembar diproses satu per satu agar dialog tidak bertumpuk.
 * Ikut sakelar Encounter TPP. Pembacaan dan penyimpanan database di thread tampilan, hanya panggilan SATUSEHAT di background.
 */
public class SatuSehatBayiGabung {
    private final Connection koneksi=koneksiDB.condb();
    private final EncounterTPP encounter=new EncounterTPP();
    private final IhsPasienCache cacheIhs=new IhsPasienCache();
    private final OtorisasiEncounter otorisasi=new OtorisasiEncounter();
    private final Component induk;
    /** {no_rawat bayi, kelahiran ke} */
    private final List<String[]> antrean;
    /** dipanggil setiap status bayi berubah (mis. tampil() Ranap Gabung yang memperbarui chip), boleh null */
    private final Runnable segarkan;
    /** no_rawat bayi yang sedang diproses di PC ini, untuk chip "Mengirim..." */
    private static final java.util.Set<String> SEDANG=java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<String,Boolean>());

    private SatuSehatBayiGabung(Component induk,List<String[]> antrean,Runnable segarkan){
        this.induk=induk;
        this.antrean=new ArrayList<>(antrean);
        this.segarkan=segarkan;
    }

    /**
     * Dipanggil setelah Simpan Ranap Gabung; diam bila sakelar Encounter TPP mati.
     * @param induk form pemanggil, untuk letak dialog
     * @param bayi daftar {no_rawat bayi, kelahiran ke (1, 2, 3 untuk kembar)} yang baru disimpan
     * @param segarkan dipanggil setiap status bayi berubah, boleh null
     */
    public static void proses(Component induk,List<String[]> bayi,Runnable segarkan){
        if(!EncounterTPP.aktif()||bayi.isEmpty()){
            return;
        }
        new SatuSehatBayiGabung(induk,bayi,segarkan).lanjut(0,false);
    }

    /**
     * Kirim ulang dari klik kanan / chip Ranap Gabung (mis. saat Simpan sakelar mati atau SATUSEHAT gangguan).
     */
    public static void kirimManual(Component induk,String noRawat,Runnable segarkan){
        if(!EncounterTPP.aktif()){
            JOptionPane.showMessageDialog(induk,"Sakelar Encounter TPP sedang mati, IHS & Encounter bayi tidak dikirim.","SATUSEHAT Bayi",JOptionPane.INFORMATION_MESSAGE);
            return;
        }else if(SEDANG.contains(noRawat)){
            JOptionPane.showMessageDialog(induk,"IHS & Encounter bayi ini sedang dikirim, tunggu sebentar.","SATUSEHAT Bayi",JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        boolean terkirim=false;
        try{
            EncounterTPP.Data data=new EncounterTPP().baca(noRawat);
            terkirim=(data!=null)&&!data.idEncounter.equals("");
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
        }
        if(terkirim){
            JOptionPane.showMessageDialog(induk,"Encounter bayi ini sudah terkirim.","SATUSEHAT Bayi",JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        System.out.println("SatuSehatBayiGabung: kirim manual no_rawat="+noRawat+" petugas="+akses.getkode());
        List<String[]> bayi=new ArrayList<>();
        bayi.add(new String[]{noRawat,"1"});
        new SatuSehatBayiGabung(induk,bayi,segarkan).lanjut(0,false);
    }

    /** true bila IHS & Encounter bayi ini sedang diproses di PC ini (chip "Mengirim..."). */
    static boolean sedangDiproses(String noRawat){
        return SEDANG.contains(noRawat);
    }

    private void segarkan(){
        if(segarkan!=null){
            segarkan.run();
        }
    }

    /** Data bayi yang dibutuhkan untuk mendaftarkan IHS, dibaca di thread tampilan. */
    private static class Bayi {
        EncounterTPP.Data data;
        final EncounterSatuSehat.PasienBaru pasien=new EncounterSatuSehat.PasienBaru();
        String[] namaWilayah={"","","",""};
        DataIbuSatuSehat rekamIbu=null;
        //IHS saudara kembar (bayi lain ibu yang sama), dibaca di thread tampilan
        java.util.Set<String> ihsSaudara=new java.util.HashSet<>();
    }

    /** @param sesudahPerbaikan true bila Perbaikan IHS sudah dibuka untuk bayi ini (gagal lagi langsung ke otorisasi) */
    private void lanjut(final int urutan,final boolean sesudahPerbaikan){
        if(urutan>=antrean.size()){
            return;
        }
        final String noRawat=antrean.get(urutan)[0];
        final Bayi bayi=baca(noRawat,antrean.get(urutan)[1]);
        if((bayi==null)||!bayi.data.idEncounter.equals("")){
            lanjut(urutan+1,false);
            return;
        }
        final EncounterSatuSehat.Kunjungan k=bayi.data.kunjungan;
        System.out.println("SatuSehatBayiGabung: proses no_rawat="+noRawat+" RM "+k.noRm+" kelahiran ke "+bayi.pasien.kelahiranKe+(k.ihsPasien.equals("")?"":" IHS tersimpan "+k.ihsPasien)+" petugas="+akses.getkode());
        SEDANG.add(noRawat);
        segarkan();
        new SwingWorker<Void,Void>() {
            private String ihs=k.ihsPasien,gagalIhs="";
            private boolean ihsBaru=false,daftarBaru=false;
            private EncounterSatuSehat.Hasil hasil;

            @Override
            protected Void doInBackground() {
                EncounterSatuSehat satuSehat=EncounterTPP.satuSehat();
                if(ihs.equals("")){
                    try{
                        ihs=daftarBayi(satuSehat,bayi);
                        ihsBaru=true;
                    }catch(EncounterSatuSehat.DataDitolak e){
                        gagalIhs=e.getMessage();
                    }catch(Exception e){
                        System.out.println("Notifikasi : "+e);
                        gagalIhs="SATUSEHAT tidak terhubung ("+e.getClass().getSimpleName()+"), bayi belum terdaftar.";
                    }
                }
                if(!ihs.equals("")){
                    k.ihsPasien=ihs;
                    hasil=satuSehat.kirim(k);
                }
                return null;
            }

            /** IHS bayi : bayi yang sudah terdaftar dipakai ulang; ibu yang belum ada di SATUSEHAT didaftarkan dulu. */
            private String daftarBayi(EncounterSatuSehat satuSehat,Bayi b) throws Exception {
                EncounterSatuSehat.PasienBaru p=b.pasien;
                if(!p.nikIbu.matches("\\d{16}")){
                    throw new EncounterSatuSehat.DataDitolak("NIK ibu kosong atau bukan 16 digit. Perbaiki data pasien ibu.");
                }else if(p.tglLahir.length()!=10){
                    throw new EncounterSatuSehat.DataDitolak("Tgl.Lahir bayi belum diisi.");
                }
                String hasilCari=satuSehat.cariIhsBayi(p);
                if(!hasilCari.equals("")&&b.ihsSaudara.contains(hasilCari)){
                    System.out.println("SatuSehatBayiGabung: IHS "+hasilCari+" hasil pencarian milik saudara kembar, tidak dipakai untuk RM "+k.noRm);
                    throw new EncounterSatuSehat.DataDitolak("Bayi dengan NIK ibu, tanggal lahir dan urutan kelahiran ke-"+p.kelahiranKe
                            +" di SATUSEHAT sudah dipakai saudara kembarnya.\nCek urutan kelahiran (Kelahiran ke) di Perbaikan IHS.");
                }else if(!hasilCari.equals("")){
                    return hasilCari;
                }
                String[] n=b.namaWilayah;
                String[] bps=WilayahIyem.kodeBps(n[0],n[1],n[2],n[3]);
                String[] kode=(bps==null)?null:satuSehat.kodeKemendagri(bps);
                if(kode==null){
                    System.out.println("SatuSehatBayiGabung: alamat bayi "+k.noRm+" tidak bisa dipetakan : "+String.join(", ",n));
                    throw new EncounterSatuSehat.DataDitolak("Alamat bayi tidak ditemukan di referensi wilayah :\n"+n[3]+", "+n[2]+", "+n[1]+", "+n[0]);
                }
                p.kdProvinsi=kode[0];
                p.kdKota=kode[1];
                p.kdKecamatan=kode[2];
                p.kdKelurahan=kode[3];
                if(b.rekamIbu!=null){
                    b.rekamIbu.pasangKe(satuSehat,p);
                }
                satuSehat.daftarIbuBilaBelum(p);
                daftarBaru=true;
                return satuSehat.daftarPasien(p);
            }

            @Override
            protected void done() {
                SEDANG.remove(noRawat);
                if(ihsBaru){
                    try{
                        cacheIhs.simpanBayi(k.noRm,ihs,bayi.pasien.nikIbu,daftarBaru);
                        System.out.println("SatuSehatBayiGabung: bayi "+k.noRm+" "+(daftarBaru?"didaftarkan":"ditemukan")+" di SATUSEHAT dengan NIK ibu "+bayi.pasien.nikIbu+", IHS "+ihs);
                    }catch(Exception e){
                        System.out.println("Notifikasi : "+e);
                    }
                }
                if(hasil!=null&&hasil.isTerbit()){
                    encounter.simpanKirimUlang(noRawat,hasil.idEncounter);
                    System.out.println("SatuSehatBayiGabung: Encounter TERBIT no_rawat="+noRawat+" "+hasil.idEncounter);
                }
                segarkan();
                if(hasil!=null&&hasil.isTerbit()){
                    lanjut(urutan+1,false);
                }else if(ihs.equals("")){
                    System.out.println("SatuSehatBayiGabung: IHS GAGAL no_rawat="+noRawat+" : "+gagalIhs.replace('\n',' '));
                    if(!sesudahPerbaikan){
                        JOptionPane.showMessageDialog(induk,"IHS SATUSEHAT bayi "+k.nmPasien+" belum terbit :\n"+gagalIhs
                                +"\n\nPerbaikan IHS (tab Bayi) dibuka untuk mendaftarkan bayi dengan NIK ibu.","SATUSEHAT Bayi",JOptionPane.WARNING_MESSAGE);
                        DlgQuickFixIHSTPP.buka(induk,k.noRm);
                        if(!cacheIhs.ihsBerlaku(k.noRm,k.nikPasien).equals("")){
                            lanjut(urutan,true); //IHS terbit lewat Perbaikan IHS : kirim Encounter
                            return;
                        }
                    }
                    ajukan(noRawat,"IHS bayi belum terbit : "+gagalIhs,"IHS bayi "+k.nmPasien+" belum terbit, Encounter rawat inap bayi belum bisa dikirim.");
                    segarkan();
                    lanjut(urutan+1,false);
                }else{
                    String pesan=(hasil==null)?"Encounter tidak terkirim.":hasil.pesan;
                    System.out.println("SatuSehatBayiGabung: Encounter GAGAL no_rawat="+noRawat+" : "+pesan.replace('\n',' '));
                    ajukan(noRawat,pesan,"Encounter rawat inap bayi "+k.nmPasien+" belum terbit.");
                    segarkan();
                    lanjut(urutan+1,false);
                }
            }
        }.execute();
    }

    /** Pengajuan otorisasi ENCOUNTER untuk No.Rawat bayi, atau pesan saja bila tabel otorisasi belum ada. */
    private void ajukan(String noRawat,String pesan,String judul){
        if(otorisasi.sudahDiotorisasi(noRawat)){
            return;
        }
        if(otorisasi.tersedia()){
            AlurOtorisasi.minta(induk,otorisasi,OtorisasiEncounter.ENCOUNTER,noRawat,"",pesan,judul);
        }else{
            JOptionPane.showMessageDialog(induk,judul+"\n\n"+pesan,"SATUSEHAT Bayi",JOptionPane.WARNING_MESSAGE);
        }
    }

    /**
     * Urutan kelahiran (multipleBirthInteger SATUSEHAT) = urutan No.Rawat bayi di antara bayi Ranap Gabung ibu yang sama
     * dengan tanggal lahir sama, sehingga kembar yang disimpan terpisah (bayi kedua ditambah belakangan) tetap 1, 2, 3.
     * @param cadangan dipakai bila tidak bisa dihitung
     */
    private int urutanKelahiran(String noRawat,String cadangan){
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select count(*) from ranap_gabung g inner join reg_periksa r on r.no_rawat=g.no_rawat2 "
                +"inner join pasien p on p.no_rkm_medis=r.no_rkm_medis "
                +"where g.no_rawat=(select no_rawat from ranap_gabung where no_rawat2=? limit 1) and g.no_rawat2<=? "
                +"and p.tgl_lahir=(select p2.tgl_lahir from reg_periksa r2 inner join pasien p2 on p2.no_rkm_medis=r2.no_rkm_medis where r2.no_rawat=?)")){
            ps.setString(1,noRawat);
            ps.setString(2,noRawat);
            ps.setString(3,noRawat);
            try(ResultSet rs=ps.executeQuery()){
                if(rs.next()&&rs.getInt(1)>0){
                    return rs.getInt(1);
                }
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
        }
        try{
            return Math.max(1,Integer.parseInt(cadangan));
        }catch(NumberFormatException e){
            return 1;
        }
    }

    /** IHS bayi lain dari ibu yang sama (saudara kembar), supaya IHS hasil pencarian tidak dipakai dua RM. */
    private java.util.Set<String> ihsSaudara(String noRawat,String noRm){
        java.util.Set<String> hasil=new java.util.HashSet<>();
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select i.ihs_number from ranap_gabung g inner join pasien_satusehat_ihs i on i.no_rkm_medis=g.no_rm_bayi "
                +"where g.no_rawat=(select no_rawat from ranap_gabung where no_rawat2=? limit 1) and g.no_rm_bayi<>? and i.ihs_number is not null")){
            ps.setString(1,noRawat);
            ps.setString(2,noRm);
            try(ResultSet rs=ps.executeQuery()){
                while(rs.next()){
                    hasil.add(rs.getString(1));
                }
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
        }
        return hasil;
    }

    /** @return data bayi, null bila bukan registrasi Ranap Gabung atau gagal dibaca. */
    private Bayi baca(String noRawat,String kelahiranKe){
        Bayi b=new Bayi();
        try{
            b.data=encounter.baca(noRawat);
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
            return null;
        }
        if((b.data==null)||!b.data.gabung){
            System.out.println("SatuSehatBayiGabung: "+noRawat+" bukan registrasi Ranap Gabung, dilewati");
            return null;
        }
        //periode Encounter mengikuti tanggal & jam masuk ranap gabung
        b.data.kunjungan.waktuMulai=b.data.tglRegistrasi+"T"+b.data.jamReg+"+07:00";
        EncounterSatuSehat.PasienBaru p=b.pasien;
        p.kelahiranKe=urutanKelahiran(noRawat,kelahiranKe);
        b.ihsSaudara=ihsSaudara(noRawat,b.data.kunjungan.noRm);
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select pasien.nm_pasien,ifnull(pasien.tgl_lahir,'') as tgl_lahir,pasien.jk,ifnull(pasien.alamat,'') as alamat,ifnull(pasien.nm_ibu,'') as nm_ibu,"
                +"ifnull(propinsi.nm_prop,'') as nm_prop,ifnull(kabupaten.nm_kab,'') as nm_kab,ifnull(kecamatan.nm_kec,'') as nm_kec,ifnull(kelurahan.nm_kel,'') as nm_kel,"
                +"ifnull(ibu.no_ktp,'') as nik_ibu,ifnull(ibu.nm_pasien,'') as nama_ibu "
                +"from ranap_gabung inner join reg_periksa bayi on bayi.no_rawat=ranap_gabung.no_rawat2 "
                +"inner join pasien on pasien.no_rkm_medis=bayi.no_rkm_medis "
                +"left join reg_periksa regibu on regibu.no_rawat=ranap_gabung.no_rawat left join pasien ibu on ibu.no_rkm_medis=regibu.no_rkm_medis "
                +"left join propinsi on propinsi.kd_prop=pasien.kd_prop left join kabupaten on kabupaten.kd_kab=pasien.kd_kab "
                +"left join kecamatan on kecamatan.kd_kec=pasien.kd_kec left join kelurahan on kelurahan.kd_kel=pasien.kd_kel "
                +"where ranap_gabung.no_rawat2=? limit 1")){
            ps.setString(1,noRawat);
            try(ResultSet rs=ps.executeQuery()){
                if(!rs.next()){
                    return null;
                }
                p.nama=rs.getString("nm_pasien");
                p.tglLahir=rs.getString("tgl_lahir");
                p.jk=rs.getString("jk");
                p.alamat=rs.getString("alamat");
                p.nikIbu=rs.getString("nik_ibu").trim();
                p.namaIbu=!rs.getString("nama_ibu").trim().equals("")?rs.getString("nama_ibu").trim()
                        :(rs.getString("nm_ibu").trim().equals("")?"-":rs.getString("nm_ibu").trim());
                b.namaWilayah=new String[]{rs.getString("nm_prop"),rs.getString("nm_kab"),rs.getString("nm_kec"),rs.getString("nm_kel")};
                b.rekamIbu=DataIbuSatuSehat.baca(koneksiDB.condb(),p.nikIbu);
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
            return null;
        }
        return b;
    }
}
