package modif;

import fungsi.akses;
import fungsi.koneksiDB;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javax.swing.BorderFactory;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

/**
 * Encounter SATUSEHAT di meja TPP : dikirim dari tombol cetak barcode RM / RM Rajal. Bridging SEP tidak
 * dikunci (di loket SEP dibuat sebelum cetak barcode). Aktif bila tabel setting_encounter_tpp berisi aktif='1' (berlaku untuk semua PC).
 * Semua method dipanggil dari thread tampilan; hanya panggilan ke SATUSEHAT yang berjalan di background,
 * karena koneksi database dipakai bersama seluruh aplikasi.
 */
public class EncounterTPP {
    private static final int BATAS_TUNGGU=30; //detik
    private static final ExecutorService PEKERJA=Executors.newFixedThreadPool(3,new ThreadFactory() {
        @Override
        public Thread newThread(Runnable tugas) {
            Thread t=new Thread(tugas,"EncounterTPP");
            t.setDaemon(true);
            return t;
        }
    });
    //pengiriman yang sedang berjalan per no_rawat, supaya tidak terkirim dobel
    private static final Map<String,Future<EncounterSatuSehat.Hasil>> BERJALAN=new HashMap<>();
    private static EncounterSatuSehat satuSehat;
    //dipanggil setiap selesai cetak diperiksa, supaya tampilan tombol ikut diperbarui (Registrasi dan IGD)
    private static final java.util.List<Runnable> SAAT_SELESAI=new java.util.concurrent.CopyOnWriteArrayList<>();

    /** Mendaftarkan form yang ingin diperbarui setiap pengiriman Encounter selesai. */
    static void saatSelesai(Runnable r){
        SAAT_SELESAI.add(r);
    }

    /** Sakelar diubah di PC ini : lampu di form yang terbuka diperbarui (dijalankan di thread tampilan). */
    static void kabariSakelar(){
        javax.swing.SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                kabari();
            }
        });
    }

    private static void kabari(){
        for(Runnable r:SAAT_SELESAI){
            r.run();
        }
    }
    private final Connection koneksi=koneksiDB.condb();
    private final IhsPasienCache cacheIhs=new IhsPasienCache();
    private final OtorisasiEncounter otorisasi=new OtorisasiEncounter();

    static class Data {
        final EncounterSatuSehat.Kunjungan kunjungan=new EncounterSatuSehat.Kunjungan();
        String idEncounter="",tglRegistrasi="",jamReg="",statusLanjut="",stts="";
        boolean bayi=false;
        //registrasi bayi dari Ranap Gabung : Encounter rawat inap, dokter DPJP ranap (lihat lengkapiBayiGabung)
        boolean gabung=false;
    }

    /** Sakelar untuk semua PC, dari tabel setting_encounter_tpp lewat {@link SettingEncounterTPP}. */
    static boolean aktif(){
        return SettingEncounterTPP.aktif();
    }

    /** Validasi sebelum Simpan : false bila unit belum dipetakan ke Lokasi SATUSEHAT. */
    public boolean lokasiSiap(String kdPoli){
        if(!aktif()){
            return true;
        }
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select count(*) from satu_sehat_mapping_lokasi_ralan where kd_poli=? and ifnull(id_lokasi_satusehat,'')<>''")){
            ps.setString(1,kdPoli);
            try(ResultSet rs=ps.executeQuery()){
                return rs.next()&&rs.getInt(1)>0;
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
            return true; //gagal memeriksa tidak boleh menahan pendaftaran
        }
    }

    /** Syarat Bridging SEP : hanya memeriksa, tidak mengirim. */
    public boolean sudahTerkirim(String noRawat){
        if(!aktif()){
            return true;
        }
        try{
            Data data=baca(noRawat);
            return (data==null)||!wajib(data)||otorisasi.sudahDiotorisasi(noRawat);
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
            return true; //gagal memeriksa tidak boleh menahan pelayanan
        }
    }

    /**
     * Dipanggil sebelum cetak barcode RM : kirim Encounter bila belum ada.
     * @return true bila petugas boleh melanjutkan.
     */
    public boolean bolehCetak(Component induk,String noRawat){
        boolean boleh=periksaCetak(induk,noRawat);
        //dijalankan setelah pengiriman, supaya tombol Bridging SEP mengikuti hasilnya
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                kabari();
            }
        });
        return boleh;
    }

    private boolean periksaCetak(Component induk,String noRawat){
        if(!aktif()){
            return true;
        }
        Data data;
        EncounterSatuSehat.Hasil hasil;
        try{
            data=baca(noRawat);
            if((data==null)||!wajib(data)){
                return true;
            }
            //izin IHS pasien sudah ada : Encounter pasti gagal tanpa IHS, jadi tidak dicoba dan tidak perlu menunggu
            if(otorisasi.izinIhsUntukRawat(noRawat)){
                System.out.println("EncounterTPP: LANJUT TANPA ENCOUNTER (izin IHS pasien) no_rawat="+noRawat+" petugas="+akses.getkode());
                return true;
            }
            hasil=tunggu(induk,jalankan(data));
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
            return lanjutTanpaEncounter(induk,noRawat,"Data Encounter tidak bisa diperiksa.");
        }
        if(hasil.isTerbit()){
            return true;
        }else if(otorisasi.sudahDiotorisasi(noRawat)){
            System.out.println("EncounterTPP: LANJUT DENGAN OTORISASI no_rawat="+noRawat+" petugas="+akses.getkode()+" alasan="+hasil.pesan.replace('\n',' '));
            return true;
        }else if(bolehLanjut(data,hasil)){
            String alasan=hasil.pesan;
            if(!hasil.gangguan&&data.kunjungan.kdPoli.equals("IGDK")){
                alasan=alasan+"\nPasien IGD : NIK tetap wajib dituntaskan di loket.";
            }
            return lanjutTanpaEncounter(induk,noRawat,alasan);
        }
        if(otorisasi.tersedia()){
            mintaOtorisasi(induk,noRawat,hasil.pesan);
            return false;
        }
        JOptionPane.showMessageDialog(induk,"Encounter SATUSEHAT belum terbit, proses dikunci.\n\n"+hasil.pesan,
                "Encounter SATUSEHAT",JOptionPane.WARNING_MESSAGE);
        return false;
    }

    /**
     * Proses terkunci : petugas bisa mengajukan otorisasi (disetujui supervisor/IT dari PC mana saja lewat tombol
     * Otorisasi di Registrasi). Proses tetap dihentikan sampai disetujui.
     */
    private void mintaOtorisasi(Component induk,String noRawat,String pesan){
        AlurOtorisasi.minta(induk,otorisasi,OtorisasiEncounter.ENCOUNTER,noRawat,"",pesan,"Encounter SATUSEHAT belum terbit, proses dikunci.");
    }

    /** Izin IHS_PASIEN hari ini : pasien boleh didaftarkan walau IHS belum terbit. */
    public boolean pasienDiotorisasi(String noRm){
        return otorisasi.sudahDiotorisasiPasien(noRm);
    }

    /** Mengajukan otorisasi IHS pasien (registrasi belum tersimpan, kunci No.RM). @return true bila permintaan terkirim. */
    public boolean mintaOtorisasiIhs(Component induk,String noRm,String pesan){
        return AlurOtorisasi.minta(induk,otorisasi,OtorisasiEncounter.IHS_PASIEN,"-",noRm,pesan,"IHS pasien belum terbit.");
    }

    /** Permintaan otorisasi terbaru untuk lampu Encounter, null bila belum ada. */
    public OtorisasiEncounter.Permintaan permintaanOtorisasi(String noRawat){
        return otorisasi.terakhir(noRawat);
    }

    /** @return true bila No.Rawat sudah diotorisasi supervisor/IT untuk dilanjutkan tanpa Encounter. */
    public boolean diotorisasi(String noRawat){
        return otorisasi.sudahDiotorisasi(noRawat);
    }

    /** Gagal yang masih boleh dilanjutkan dengan konfirmasi : gangguan, pasien IGD, atau bayi belum ber-NIK. */
    static boolean bolehLanjut(Data data,EncounterSatuSehat.Hasil hasil){
        return hasil.gangguan||data.kunjungan.kdPoli.equals("IGDK")
                ||(data.bayi&&!data.kunjungan.nikPasien.trim().matches("\\d{16}")&&data.kunjungan.ihsPasien.equals(""));
    }

    /**
     * Kirim Encounter di background tanpa menunggu dan tanpa mengunci (setelah Simpan Registrasi, Regist Booking,
     * dan Barcode RM di form IGD) : hasilnya tampil di lampu Encounter. Bila terbit, pantau IGD ikut tuntas.
     * Cetak barcode RM yang diklik saat pengiriman masih berjalan menunggu pengiriman yang sama, tidak mengirim dua kali.
     */
    public void kirimLatar(String noRawat){
        if(!aktif()){
            return;
        }
        try{
            Data data=baca(noRawat);
            if((data==null)||!wajib(data)){
                return;
            }
            System.out.println("EncounterTPP: kirim latar no_rawat="+noRawat+" petugas="+akses.getkode());
            jalankan(data);
            //lampu langsung menampilkan "Mengirim Encounter..."
            SwingUtilities.invokeLater(new Runnable() {
                @Override
                public void run() {
                    kabari();
                }
            });
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
        }
    }

    /**
     * Kirim ulang dari Tindak Lanjut Otorisasi (registrasi tanggal berapa pun), dibaca di thread tampilan.
     * @return alasan tidak bisa dikirim ulang, "" bila boleh (data siap di {@link #kirimSekarang}).
     */
    String siapKirimUlang(Data data){
        if(data==null){
            return "Registrasi tidak ditemukan";
        }else if(!data.idEncounter.equals("")){
            return "Sudah terkirim";
        }else if(data.stts.equals("Batal")){
            return "Registrasi batal";
        }else if(!data.statusLanjut.equals("Ralan")&&!data.gabung){
            return "Rawat inap, dikirim service SatuSehat";
        }
        //periode kunjungan mengikuti jam registrasi, bukan jam kirim ulang
        data.kunjungan.waktuMulai=data.tglRegistrasi+"T"+data.jamReg+"+07:00";
        return "";
    }

    /** Mengirim Encounter (hanya panggilan ke SATUSEHAT, boleh dari thread background). */
    static EncounterSatuSehat.Hasil kirimSekarang(Data data){
        EncounterSatuSehat.Hasil hasil=satuSehat().kirim(data.kunjungan);
        System.out.println("EncounterTPP: KIRIM ULANG (tindak lanjut otorisasi) no_rawat="+data.kunjungan.noRawat
                +(hasil.isTerbit()?" TERBIT "+hasil.idEncounter:" GAGAL "+hasil.pesan.replace('\n',' '))+" petugas="+akses.getkode());
        return hasil;
    }

    /** Menyimpan ID Encounter hasil kirim ulang (thread tampilan) dan memperbarui lampu di form yang terbuka. */
    void simpanKirimUlang(String noRawat,String idEncounter){
        simpan(noRawat,idEncounter);
        kabari();
    }

    /** Kunjungan rawat jalan/IGD hari ini yang tidak batal. */
    static boolean berlaku(Data data){
        return data.statusLanjut.equals("Ralan")&&!data.stts.equals("Batal")
                &&data.tglRegistrasi.equals(new SimpleDateFormat("yyyy-MM-dd").format(new Date()));
    }

    private boolean wajib(Data data){
        return data.idEncounter.equals("")&&berlaku(data)
                //WNA belum punya jalur IHS (identitas paspor), tidak boleh menahan pelayanan
                &&!(data.kunjungan.ihsPasien.equals("")&&wnaTanpaNik(data.kunjungan.nmPasien,data.kunjungan.nikPasien));
    }

    /** Pasien WNA (nama memuat kata WNA) tanpa NIK 16 digit. */
    static boolean wnaTanpaNik(String nmPasien,String nik){
        return nmPasien.toUpperCase().matches(".*\\bWNA\\b.*")&&!nik.trim().matches("\\d{16}");
    }

    //Lab, Radiologi, Farmasi, Rehab Medik, Gizi : registrasi sering tanpa dokter
    private static final List<String> POLI_PENUNJANG=Arrays.asList("U0012","U0013","U0029","U0016","U0024");

    /**
     * Poli penunjang dengan dokter "-", supaya Encounter langsung bisa terbit saat registrasi. Urutan : pengisi SOAP
     * kunjungan ini, dokter penanggung jawab Lab/Radiologi (set_pjlab), lalu dokter kunjungan pasien terakhir.
     * Hanya yang NIK-nya 16 digit.
     */
    private void lengkapiDokterPenunjang(Data data){
        EncounterSatuSehat.Kunjungan k=data.kunjungan;
        if(!POLI_PENUNJANG.contains(k.kdPoli)||!(k.kdDokter.trim().equals("-")||k.kdDokter.trim().equals(""))){
            return;
        }
        pakaiDokter(k,"select pegawai.nik,pegawai.nama,pegawai.no_ktp from pemeriksaan_ralan inner join pegawai on pegawai.nik=pemeriksaan_ralan.nip "
                +"where pemeriksaan_ralan.no_rawat=? and pegawai.no_ktp regexp '^[0-9]{16}$' "
                +"order by pemeriksaan_ralan.tgl_perawatan,pemeriksaan_ralan.jam_rawat limit 1",k.noRawat);
        String penanggungJawab=k.kdPoli.equals("U0012")?"kd_dokterlab":(k.kdPoli.equals("U0013")?"kd_dokterrad":"");
        if(!penanggungJawab.equals("")){
            pakaiDokter(k,"select pegawai.nik,pegawai.nama,pegawai.no_ktp from set_pjlab inner join pegawai on pegawai.nik=set_pjlab."
                +penanggungJawab+" where pegawai.no_ktp regexp '^[0-9]{16}$' and ?<>'' limit 1",k.noRawat);
        }
        pakaiDokter(k,"select pegawai.nik,pegawai.nama,pegawai.no_ktp from reg_periksa inner join pegawai on pegawai.nik=reg_periksa.kd_dokter "
                +"where reg_periksa.no_rkm_medis=? and reg_periksa.kd_dokter<>'-' and reg_periksa.tgl_registrasi<=curdate() and pegawai.no_ktp regexp '^[0-9]{16}$' "
                +"order by reg_periksa.tgl_registrasi desc,reg_periksa.jam_reg desc limit 1",k.noRm);
    }

    /** Kandidat pertama menjadi dokter kunjungan, berikutnya disimpan sebagai cadangan. */
    private void pakaiDokter(EncounterSatuSehat.Kunjungan k,String sql,String isi){
        try(PreparedStatement ps=koneksi.prepareStatement(sql)){
            ps.setString(1,isi);
            try(ResultSet rs=ps.executeQuery()){
                if(rs.next()){
                    if(k.kdDokter.trim().equals("-")||k.kdDokter.trim().equals("")){
                        k.kdDokter=rs.getString(1);
                        k.nmDokter=rs.getString(2);
                        k.nikDokter=rs.getString(3);
                    }else{
                        k.cadanganDokter.add(new String[]{rs.getString(2),rs.getString(3)});
                    }
                }
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
        }
    }

    /**
     * Dipanggil setelah IHS pasien diperbaiki : Encounter kunjungan 7 hari terakhir (sebelum hari ini) yang belum
     * terbit dikirim di belakang layar, periodenya mengikuti jam registrasi. Kunjungan hari ini dikirim lewat lampu.
     * Dipanggil dari thread tampilan.
     */
    public void kirimTertunda(String noRm){
        if(!aktif()){
            return;
        }
        final List<Data> daftar=new ArrayList<>();
        try{
            List<String> nomor=new ArrayList<>();
            try(PreparedStatement ps=koneksi.prepareStatement(
                    "select reg_periksa.no_rawat from reg_periksa left join satu_sehat_encounter on satu_sehat_encounter.no_rawat=reg_periksa.no_rawat "
                    +"where reg_periksa.no_rkm_medis=? and reg_periksa.tgl_registrasi>=date_sub(curdate(),interval 7 day) "
                    +"and reg_periksa.tgl_registrasi<curdate() and satu_sehat_encounter.no_rawat is null")){
                ps.setString(1,noRm);
                try(ResultSet rs=ps.executeQuery()){
                    while(rs.next()){
                        nomor.add(rs.getString(1));
                    }
                }
            }
            for(String noRawat:nomor){
                Data data=baca(noRawat);
                if(siapKirimUlang(data).equals("")&&!(data.kunjungan.ihsPasien.equals("")
                        &&!data.kunjungan.nikPasien.trim().matches("\\d{16}"))){
                    daftar.add(data);
                }
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
        }
        if(daftar.isEmpty()){
            return;
        }
        new SwingWorker<Void,Object[]>() {
            @Override
            protected Void doInBackground() {
                for(Data data:daftar){
                    publish(new Object[]{data.kunjungan.noRawat,satuSehat().kirim(data.kunjungan)});
                }
                return null;
            }
            @Override
            protected void process(List<Object[]> hasil) {
                for(Object[] baris:hasil){
                    String noRawat=(String)baris[0];
                    EncounterSatuSehat.Hasil kirim=(EncounterSatuSehat.Hasil)baris[1];
                    System.out.println("EncounterTPP: kirim tertunda no_rawat="+noRawat
                            +(kirim.isTerbit()?" TERBIT "+kirim.idEncounter:" GAGAL "+kirim.pesan.replace('\n',' ')));
                    if(kirim.isTerbit()){
                        simpanKirimUlang(noRawat,kirim.idEncounter);
                    }
                }
            }
        }.execute();
    }

    private boolean lanjutTanpaEncounter(Component induk,String noRawat,String alasan){
        Object[] pilihan={"Lanjut","Batal"};
        boolean lanjut=JOptionPane.showOptionDialog(induk,"Encounter SATUSEHAT belum terbit.\n\n"+alasan+"\n\nTetap lanjutkan?",
                "Encounter SATUSEHAT",JOptionPane.YES_NO_OPTION,JOptionPane.WARNING_MESSAGE,null,pilihan,pilihan[1])==JOptionPane.YES_OPTION;
        if(lanjut){
            System.out.println("EncounterTPP: LANJUT TANPA ENCOUNTER no_rawat="+noRawat+" petugas="+akses.getkode()+" alasan="+alasan.replace('\n',' '));
        }
        return lanjut;
    }

    Data baca(String noRawat) throws Exception {
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select reg_periksa.no_rkm_medis,pasien.nm_pasien,ifnull(pasien.no_ktp,'') as nik,reg_periksa.kd_dokter,pegawai.nama,"+
                "ifnull(pegawai.no_ktp,'') as nikdokter,reg_periksa.kd_poli,poliklinik.nm_poli,"+
                "ifnull(satu_sehat_mapping_lokasi_ralan.id_lokasi_satusehat,'') as idlokasi,"+
                "ifnull(satu_sehat_encounter.id_encounter,'') as idencounter,reg_periksa.tgl_registrasi,reg_periksa.jam_reg,reg_periksa.status_lanjut,reg_periksa.stts,"+
                "ifnull(timestampdiff(year,pasien.tgl_lahir,reg_periksa.tgl_registrasi),1) as umur "+
                "from reg_periksa inner join pasien on pasien.no_rkm_medis=reg_periksa.no_rkm_medis "+
                "inner join poliklinik on poliklinik.kd_poli=reg_periksa.kd_poli "+
                "left join pegawai on pegawai.nik=reg_periksa.kd_dokter "+
                "left join satu_sehat_mapping_lokasi_ralan on satu_sehat_mapping_lokasi_ralan.kd_poli=reg_periksa.kd_poli "+
                "left join satu_sehat_encounter on satu_sehat_encounter.no_rawat=reg_periksa.no_rawat "+
                "where reg_periksa.no_rawat=?")){
            ps.setString(1,noRawat);
            try(ResultSet rs=ps.executeQuery()){
                if(!rs.next()){
                    return null;
                }
                Data data=new Data();
                EncounterSatuSehat.Kunjungan k=data.kunjungan;
                k.noRawat=noRawat;
                k.noRm=rs.getString("no_rkm_medis");
                k.nmPasien=rs.getString("nm_pasien");
                k.nikPasien=rs.getString("nik");
                k.kdDokter=rs.getString("kd_dokter");
                k.nmDokter=rs.getString("nama")==null?k.kdDokter:rs.getString("nama");
                k.nikDokter=rs.getString("nikdokter")==null?"":rs.getString("nikdokter");
                k.kdPoli=rs.getString("kd_poli");
                k.nmPoli=rs.getString("nm_poli");
                k.idLokasi=rs.getString("idlokasi");
                data.idEncounter=rs.getString("idencounter");
                data.tglRegistrasi=rs.getString("tgl_registrasi");
                data.jamReg=rs.getString("jam_reg");
                data.statusLanjut=rs.getString("status_lanjut");
                data.stts=rs.getString("stts");
                data.bayi=rs.getInt("umur")<1;
                //IHS tersimpan dipakai langsung, tanpa mencari ulang lewat NIK (bayi : terdaftar dengan NIK ibu)
                k.ihsPasien=cacheIhs.ihsBerlaku(k.noRm,k.nikPasien);
                lengkapiDokterPenunjang(data);
                if(data.statusLanjut.equals("Ranap")){
                    lengkapiBayiGabung(data);
                }
                return data;
            }
        }
    }

    /**
     * Registrasi bayi dari Ranap Gabung (DlgRanapGabung) berstatus Ranap dengan dokter "-" : dokter diganti DPJP ranap,
     * lokasi diambil dari kamar (satu_sehat_mapping_lokasi_ranap, cadangan : lokasi unit registrasi seperti Khanza asli),
     * kelas Encounter IMP. Bukan registrasi Ranap Gabung atau gagal dibaca : data tidak diubah.
     */
    private void lengkapiBayiGabung(Data data){
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select ifnull(dpjp_ranap.kd_dokter,'') as kd_dokter,ifnull(pegawai.nama,'') as nama,ifnull(pegawai.no_ktp,'') as nikdokter,"+
                "ifnull(permintaan_ranap.kd_kamar,'') as kd_kamar,ifnull(bangsal.nm_bangsal,'') as nm_bangsal,"+
                "ifnull(satu_sehat_mapping_lokasi_ranap.id_lokasi_satusehat,'') as idlokasi "+
                "from ranap_gabung left join dpjp_ranap on dpjp_ranap.no_rawat=ranap_gabung.no_rawat2 "+
                "left join pegawai on pegawai.nik=dpjp_ranap.kd_dokter "+
                "left join permintaan_ranap on permintaan_ranap.no_rawat=ranap_gabung.no_rawat2 "+
                "left join kamar on kamar.kd_kamar=permintaan_ranap.kd_kamar left join bangsal on bangsal.kd_bangsal=kamar.kd_bangsal "+
                "left join satu_sehat_mapping_lokasi_ranap on satu_sehat_mapping_lokasi_ranap.kd_kamar=permintaan_ranap.kd_kamar "+
                "where ranap_gabung.no_rawat2=? limit 1")){
            ps.setString(1,data.kunjungan.noRawat);
            try(ResultSet rs=ps.executeQuery()){
                if(!rs.next()){
                    return;
                }
                EncounterSatuSehat.Kunjungan k=data.kunjungan;
                data.gabung=true;
                k.rawatInap=true;
                k.kdDokter=rs.getString("kd_dokter");
                k.nmDokter=rs.getString("nama").equals("")?k.kdDokter:rs.getString("nama");
                k.nikDokter=rs.getString("nikdokter");
                if(!rs.getString("idlokasi").equals("")){
                    k.idLokasi=rs.getString("idlokasi");
                    k.nmPoli=rs.getString("nm_bangsal").equals("")?rs.getString("kd_kamar"):rs.getString("nm_bangsal")+" ("+rs.getString("kd_kamar")+")";
                }
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
        }
    }

    static synchronized EncounterSatuSehat satuSehat(){
        if(satuSehat==null){
            String secret="",client="",organisasi="";
            try{
                secret=koneksiDB.SECRETKEYSATUSEHAT();
                client=koneksiDB.CLIENTIDSATUSEHAT();
                organisasi=koneksiDB.IDSATUSEHAT();
            }catch(Exception e){
                System.out.println("Notifikasi : "+e);
            }
            satuSehat=new EncounterSatuSehat(koneksiDB.URLAUTHSATUSEHAT(),koneksiDB.URLFHIRSATUSEHAT(),client,secret,organisasi);
        }
        return satuSehat;
    }

    Future<EncounterSatuSehat.Hasil> jalankan(final Data data){
        final String noRawat=data.kunjungan.noRawat;
        Future<EncounterSatuSehat.Hasil> tugas=BERJALAN.get(noRawat);
        if((tugas!=null)&&!tugas.isDone()){
            return tugas;
        }
        final EncounterSatuSehat pengirim=satuSehat();
        tugas=PEKERJA.submit(new java.util.concurrent.Callable<EncounterSatuSehat.Hasil>() {
            @Override
            public EncounterSatuSehat.Hasil call() {
                final EncounterSatuSehat.Hasil hasil=pengirim.kirim(data.kunjungan);
                if(!hasil.isTerbit()){
                    System.out.println("EncounterTPP: "+noRawat+" belum terbit : "+hasil.pesan);
                }
                //lampu diperbarui juga saat jawaban datang setelah petugas berhenti menunggu (lewat batas tunggu)
                SwingUtilities.invokeLater(new Runnable() {
                    @Override
                    public void run() {
                        if(hasil.isTerbit()){
                            simpan(noRawat,hasil.idEncounter);
                        }
                        kabari();
                    }
                });
                return hasil;
            }
        });
        BERJALAN.put(noRawat,tugas);
        return tugas;
    }

    /** true bila Encounter untuk no_rawat ini sedang dikirim di PC ini. */
    boolean sedangDikirim(String noRawat){
        Future<EncounterSatuSehat.Hasil> tugas=BERJALAN.get(noRawat);
        return (tugas!=null)&&!tugas.isDone();
    }

    /** Hasil pengiriman terakhir yang sudah selesai, null bila belum pernah atau masih berjalan. */
    EncounterSatuSehat.Hasil hasilTerakhir(String noRawat){
        Future<EncounterSatuSehat.Hasil> tugas=BERJALAN.get(noRawat);
        if((tugas==null)||!tugas.isDone()){
            return null;
        }
        try{
            return tugas.get();
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
            return null;
        }
    }

    private void simpan(String noRawat,String idEncounter){
        try(PreparedStatement ps=koneksi.prepareStatement("insert ignore into satu_sehat_encounter(no_rawat,id_encounter) values(?,?)")){
            ps.setString(1,noRawat);
            ps.setString(2,idEncounter);
            ps.executeUpdate();
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
        }
    }

    /** Menunggu pengiriman sambil menampilkan tanda proses. */
    private EncounterSatuSehat.Hasil tunggu(Component induk,final Future<EncounterSatuSehat.Hasil> tugas) throws Exception {
        if(tugas.isDone()){
            return tugas.get();
        }
        final JDialog proses=new JDialog(induk==null?null:SwingUtilities.getWindowAncestor(induk),"Encounter SATUSEHAT",Dialog.ModalityType.APPLICATION_MODAL);
        JProgressBar batang=new JProgressBar();
        batang.setIndeterminate(true);
        JPanel isi=new JPanel(new BorderLayout(0,8));
        isi.setBorder(BorderFactory.createEmptyBorder(14,20,14,20));
        isi.add(new JLabel("Mengirim Encounter ke SATUSEHAT, mohon tunggu..."),BorderLayout.NORTH);
        isi.add(batang,BorderLayout.SOUTH);
        proses.setContentPane(isi);
        proses.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        proses.pack();
        proses.setLocationRelativeTo(induk);
        SwingWorker<EncounterSatuSehat.Hasil,Void> penunggu=new SwingWorker<EncounterSatuSehat.Hasil,Void>() {
            @Override
            protected EncounterSatuSehat.Hasil doInBackground() throws Exception {
                try{
                    return tugas.get(BATAS_TUNGGU,TimeUnit.SECONDS);
                }catch(TimeoutException e){
                    return EncounterSatuSehat.Hasil.gagalSambung("SATUSEHAT belum menjawab setelah "+BATAS_TUNGGU+" detik.");
                }
            }
            @Override
            protected void done() {
                proses.dispose();
            }
        };
        penunggu.execute();
        proses.setVisible(true); //berhenti di sini sampai done() menutup dialog
        return penunggu.get();
    }
}
