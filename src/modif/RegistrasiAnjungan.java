package modif;

import fungsi.akses;
import fungsi.koneksiDB;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Data tiket antrean anjungan dan simpan registrasi tiket Onsite.
 * Simpan memakai koneksi tersendiri, karena koneksiDB.condb() dipakai bersama seluruh aplikasi
 * (termasuk thread antrol) sehingga query lain bisa ikut ter-commit / rollback.
 */
public class RegistrasiAnjungan {
    // nama lock sama dengan aplikasi anjungan, jangan diganti
    private static final String NAMA_LOCK="anjungan_registrasi";
    private static final int TUNGGU_LOCK=10,MAKS_COBA=5,DATA_GANDA=1062;
    // registrasi langsung di Khanza : tanpa nomor FO. Kategori selain A/B dan urut mulai 10001 supaya
    // nomor FO berikutnya di anjungan (urut terbesar per A/B) tidak melompat
    private static final String KATEGORI_LANGSUNG="-";
    private static final int URUT_LANGSUNG=10000;
    private final Connection koneksi=koneksiDB.condb();
    // No.Reg booking yang dipakai simpan terakhir, kosong bila tidak memakai booking
    private String booking="";
    // No.Reg registrasi dan nomor Lembar 2 (kode poli - huruf + No.Reg 3 digit, sama dengan aplikasi anjungan) ikut ditulis ke tiket,
    // dipakai kolom No.Reg dialog dan nomor panggil poli. Tiket yang sudah punya nomor Lembar 2 (reserve lama) tidak diubah.
    private static final String ISI_NOREG="anjungan_antrean_poli.no_reg_reserved=?,anjungan_antrean_poli.no_tiket_poli="+
        "if(anjungan_antrean_poli.no_tiket_poli='',concat(anjungan_antrean_poli.kode_poli,'-',anjungan_antrean_poli.kategori_huruf,"+
        "if(?regexp '^[0-9]+$',lpad(cast(? as unsigned),greatest(3,char_length(cast(? as unsigned))),'0'),?)),anjungan_antrean_poli.no_tiket_poli),";
    private String pesan="";
    // simpan terakhir gagal karena No.Reg dari isNumber() keburu dipakai registrasi lain
    private boolean noregterpakai=false;

    /** Jumlah tiket hari ini yang belum dilayani, -1 bila gagal dibaca. */
    public int jumlahMenunggu(){
        int jumlah=-1;
        try (PreparedStatement ps=koneksi.prepareStatement(
                "select count(*) from side_db.anjungan_antrean_poli where anjungan_antrean_poli.tanggal=curdate() "+
                "and anjungan_antrean_poli.status_fo in ('MENUNGGU','DIPANGGIL')");
             ResultSet rs=ps.executeQuery()) {
            if(rs.next()){
                jumlah=rs.getInt(1);
            }
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
        }
        return jumlah;
    }

    /** Jumlah tiket hari ini yang belum dilayani (MENUNGGU, DIPANGGIL) per "kd_poli|kd_dokter". */
    public Map<String,Integer> jumlahMenungguPerDokter() throws SQLException {
        Map<String,Integer> hasil=new LinkedHashMap<>();
        try (PreparedStatement ps=koneksi.prepareStatement(
                "select anjungan_antrean_poli.kd_poli,anjungan_antrean_poli.kd_dokter,count(*) from side_db.anjungan_antrean_poli "+
                "where anjungan_antrean_poli.tanggal=curdate() and anjungan_antrean_poli.status_fo in ('MENUNGGU','DIPANGGIL') "+
                "group by anjungan_antrean_poli.kd_poli,anjungan_antrean_poli.kd_dokter");
             ResultSet rs=ps.executeQuery()) {
            while(rs.next()){
                hasil.put(rs.getString(1)+"|"+rs.getString(2),rs.getInt(3));
            }
        }
        return hasil;
    }

    /**
     * Antrean dokter yang ditutup hari ini (side_db.anjungan_tutup_antrean, menu Antrean Dokter Hari Ini) per
     * "kd_poli|kd_dokter", isi {keterangan misal "Dokter Cuti, 10:15", nama dokter, nama poli}.
     * Hanya yang ditutup petugas (Cuti / Pendaftaran Ditutup); tutup otomatis karena jam praktik lewat tidak ikut.
     * Tabel belum ada atau gagal dibaca : kosong.
     */
    public Map<String,String[]> antreanDitutup(){
        Map<String,String[]> hasil=new LinkedHashMap<>();
        try (PreparedStatement ps=koneksi.prepareStatement(
                "select tutup.kd_poli,tutup.kd_dokter,ifnull(alasan.alasan,''),time_format(tutup.jam_tutup,'%H:%i'),"+
                "ifnull(dokter.nm_dokter,tutup.kd_dokter),ifnull(poliklinik.nm_poli,tutup.kd_poli) "+
                "from side_db.anjungan_tutup_antrean as tutup left join side_db.anjungan_tutup_alasan as alasan "+
                "on alasan.tanggal=tutup.tanggal and alasan.kd_poli=tutup.kd_poli and alasan.kd_dokter=tutup.kd_dokter "+
                "left join dokter on dokter.kd_dokter=convert(tutup.kd_dokter using latin1) "+
                "left join poliklinik on poliklinik.kd_poli=convert(tutup.kd_poli using latin1) "+
                "where tutup.tanggal=curdate() order by tutup.jam_tutup");
             ResultSet rs=ps.executeQuery()) {
            while(rs.next()){
                String alasan=rs.getString(3);
                if(alasan.equals(fungsi.AntrianPoli.ALASAN_OTOMATIS)){
                    continue;
                }
                alasan=alasan.equals(fungsi.AntrianPoli.ALASAN_CUTI)?"Dokter Cuti":alasan.equals(fungsi.AntrianPoli.ALASAN_SELESAI)?"Pendaftaran Ditutup":"Ditutup";
                hasil.put(rs.getString(1)+"|"+rs.getString(2),new String[]{alasan+", "+rs.getString(4),rs.getString(5),rs.getString(6)});
            }
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
        }
        return hasil;
    }

    /**
     * Tiket hari ini, WEBSITE paling atas lalu urut waktu cetak.
     * Kolom side_db utf8mb4 dikonversi ke latin1 supaya index tabel utama tetap terpakai.
     * @param kddokter  kosong untuk semua dokter
     * @param status    kosong : belum selesai (MENUNGGU, DIPANGGIL, DILAYANI), SEMUA : semua status, selain itu satu status_fo
     */
    public List<TiketAnjungan> daftarTiket(String kdpoli,String kddokter,String status) throws SQLException {
        List<TiketAnjungan> hasil=new ArrayList<>();
        try (PreparedStatement ps=koneksi.prepareStatement(
                "select tiket.id,tiket.tanggal,tiket.kd_dokter,ifnull(dokter.nm_dokter,'') as nm_dokter,tiket.kd_poli,ifnull(poliklinik.nm_poli,'') as nm_poli,"+
                "tiket.kategori_huruf,tiket.jalur,tiket.cara_bayar_detail,tiket.no_tiket_fo,tiket.no_reg_reserved,ifnull(tiket.no_rawat,'') as no_rawat,"+
                "tiket.status_fo,ifnull(tiket.meja_fo,'') as meja_fo,time(tiket.waktu_cetak) as jam_cetak,ifnull(reg_periksa.no_rkm_medis,'') as no_rkm_medis,ifnull(reg_periksa.stts,'') as stts "+
                "from side_db.anjungan_antrean_poli as tiket "+
                "left join dokter on dokter.kd_dokter=convert(tiket.kd_dokter using latin1) "+
                "left join poliklinik on poliklinik.kd_poli=convert(tiket.kd_poli using latin1) "+
                "left join reg_periksa on reg_periksa.no_rawat=convert(tiket.no_rawat using latin1) "+
                "where tiket.tanggal=curdate() "+(kdpoli.equals("")?"":"and tiket.kd_poli=? ")+(kddokter.equals("")?"":"and tiket.kd_dokter=? ")+
                (status.equals("")?"and tiket.status_fo in ('MENUNGGU','DIPANGGIL','DILAYANI') ":status.equals("SEMUA")?"":"and tiket.status_fo=? ")+
                "order by if(tiket.jalur='WEBSITE',0,1),tiket.waktu_cetak,tiket.id")) {
            int i=1;
            if(!kdpoli.equals("")){
                ps.setString(i++,kdpoli);
            }
            if(!kddokter.equals("")){
                ps.setString(i++,kddokter);
            }
            if(!status.equals("")&&!status.equals("SEMUA")){
                ps.setString(i,status);
            }
            try (ResultSet rs=ps.executeQuery()) {
                while(rs.next()){
                    TiketAnjungan tiket=new TiketAnjungan();
                    tiket.id=rs.getLong("id");
                    tiket.tanggal=rs.getString("tanggal");
                    tiket.kddokter=rs.getString("kd_dokter");
                    tiket.nmdokter=rs.getString("nm_dokter");
                    tiket.kdpoli=rs.getString("kd_poli");
                    tiket.nmpoli=rs.getString("nm_poli");
                    tiket.kategori=rs.getString("kategori_huruf");
                    tiket.jalur=rs.getString("jalur");
                    tiket.carabayar=rs.getString("cara_bayar_detail");
                    tiket.notiketfo=rs.getString("no_tiket_fo");
                    tiket.noreg=rs.getString("no_reg_reserved");
                    tiket.norawat=rs.getString("no_rawat");
                    tiket.status=rs.getString("status_fo");
                    tiket.jamcetak=rs.getString("jam_cetak");
                    tiket.norm=rs.getString("no_rkm_medis");
                    tiket.meja=rs.getString("meja_fo");
                    tiket.sttsregistrasi=rs.getString("stts");
                    hasil.add(tiket);
                }
            }
        }
        return hasil;
    }

    /** Status terbaru tiket, kosong bila tidak ditemukan. */
    public String statusTiket(long id) throws SQLException {
        try (PreparedStatement ps=koneksi.prepareStatement(
                "select anjungan_antrean_poli.status_fo from side_db.anjungan_antrean_poli where anjungan_antrean_poli.id=? and anjungan_antrean_poli.tanggal=curdate()")) {
            ps.setLong(1,id);
            try (ResultSet rs=ps.executeQuery()) {
                return rs.next()?rs.getString(1):"";
            }
        }
    }

    /** true bila reserve No.Reg tiket Onsite masih ada di antriloketcetak. */
    public boolean isReserveAda(TiketAnjungan tiket) throws SQLException {
        return ambilAngka(koneksi,"select count(*) from antriloketcetak where antriloketcetak.tanggal=? and antriloketcetak.kd_poli=? "+
            "and antriloketcetak.kd_dokter=? and antriloketcetak.nomor=? and antriloketcetak.asal='Baru'",
            tiket.tanggal,tiket.kdpoli,tiket.kddokter,tiket.noreg)>0;
    }

    /** Tiket hari ini milik no_rawat yang belum selesai (id, nomor, kategori, cara bayar), null bila bukan pasien anjungan atau sudah selesai. */
    public TiketAnjungan tiketAktif(String norawat){
        TiketAnjungan tiket=null;
        try (PreparedStatement ps=koneksi.prepareStatement(
                "select anjungan_antrean_poli.id,if(anjungan_antrean_poli.no_tiket_fo='',anjungan_antrean_poli.no_tiket_poli,anjungan_antrean_poli.no_tiket_fo) as nomor,"+
                "anjungan_antrean_poli.kategori_huruf,anjungan_antrean_poli.cara_bayar_detail from side_db.anjungan_antrean_poli "+
                "where anjungan_antrean_poli.no_rawat=? and anjungan_antrean_poli.tanggal=curdate() "+
                "and anjungan_antrean_poli.status_fo in ('MENUNGGU','DIPANGGIL','DILAYANI')")) {
            ps.setString(1,norawat);
            try (ResultSet rs=ps.executeQuery()) {
                if(rs.next()){
                    tiket=new TiketAnjungan();
                    tiket.id=rs.getLong("id");
                    tiket.notiketfo=rs.getString("nomor");
                    tiket.kategori=rs.getString("kategori_huruf");
                    tiket.carabayar=rs.getString("cara_bayar_detail");
                }
            }
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
        }
        return tiket;
    }

    /**
     * Menandai tiket SELESAI (Task ID 3) setelah barcode dicetak. Tidak lewat API anjungan, karena Selesai di sana
     * menulis ulang antripoli menjadi status 0 dan bisa mencetak label lagi.
     */
    public boolean selesaikan(long id,String petugas){
        try {
            return jalankan(koneksi,"update side_db.anjungan_antrean_poli set anjungan_antrean_poli.status_fo='SELESAI',"+
                "anjungan_antrean_poli.jam_dipanggil=ifnull(anjungan_antrean_poli.jam_dipanggil,now()),anjungan_antrean_poli.jam_selesai=now(),"+
                "anjungan_antrean_poli.petugas_fo=? where anjungan_antrean_poli.id=? and anjungan_antrean_poli.tanggal=curdate() "+
                "and anjungan_antrean_poli.status_fo in ('MENUNGGU','DIPANGGIL','DILAYANI')",petugas,id+"")==1;
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
            return false;
        }
    }

    /** Dokter yang praktik hari ini ditambah dokter yang punya tiket hari ini (kode, nama). */
    /** Poli yang praktik hari ini atau punya tiket hari ini (kode → nama). */
    public Map<String,String> daftarPoli(){
        Map<String,String> hasil=new LinkedHashMap<>();
        isiDokter(hasil,
            "select poliklinik.kd_poli,poliklinik.nm_poli from poliklinik where poliklinik.kd_poli in "+
            "(select jadwal.kd_poli from jadwal where jadwal.hari_kerja=elt(dayofweek(curdate()),'AKHAD','SENIN','SELASA','RABU','KAMIS','JUMAT','SABTU')) "+
            "or poliklinik.kd_poli in (select convert(tiket.kd_poli using latin1) from side_db.anjungan_antrean_poli as tiket where tiket.tanggal=curdate()) "+
            "order by poliklinik.nm_poli");
        return hasil;
    }

    /** Dokter yang praktik hari ini atau punya tiket hari ini (kode → nama), kdpoli "" berarti semua poli. */
    public Map<String,String> daftarDokter(String kdpoli){
        Map<String,String> hasil=new LinkedHashMap<>();
        String poli=kdpoli.equals("")?"":"and jadwal.kd_poli=? ";
        isiDokter(hasil,
            "select distinct dokter.kd_dokter,dokter.nm_dokter from jadwal inner join dokter on dokter.kd_dokter=jadwal.kd_dokter "+
            "where jadwal.hari_kerja=elt(dayofweek(curdate()),'AKHAD','SENIN','SELASA','RABU','KAMIS','JUMAT','SABTU') "+poli+"order by dokter.nm_dokter",kdpoli);
        isiDokter(hasil,
            "select distinct dokter.kd_dokter,dokter.nm_dokter from side_db.anjungan_antrean_poli as tiket "+
            "inner join dokter on dokter.kd_dokter=convert(tiket.kd_dokter using latin1) where tiket.tanggal=curdate() "+poli.replace("jadwal.","tiket.")+"order by dokter.nm_dokter",kdpoli);
        return hasil;
    }

    // isi kode → nama dari query, parameter "" diabaikan (query tanpa filter)
    private void isiDokter(Map<String,String> hasil,String sql,String... parameter){
        try (PreparedStatement ps=koneksi.prepareStatement(sql)) {
            int i=1;
            for(String isi:parameter){
                if(!isi.equals("")){
                    ps.setString(i++,isi);
                }
            }
            try (ResultSet rs=ps.executeQuery()) {
                while(rs.next()){
                    hasil.put(rs.getString(1),rs.getString(2));
                }
            }
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
        }
    }

    /**
     * Mencatat registrasi yang dibuat langsung di Khanza (tanpa tiket anjungan) ke antrean anjungan :
     * nomor FO kosong, langsung DILAYANI. Hanya registrasi hari ini dan bukan IGD.
     * @param jalur ONSITE, atau BOOKING bila dari menu Booking Registrasi
     * @return false bila seharusnya dicatat tetapi gagal
     */
    public boolean catatLangsung(String norawat,String petugas,String jalur){
        try (PreparedStatement ps=koneksi.prepareStatement(
                "select reg_periksa.tgl_registrasi,reg_periksa.kd_poli,reg_periksa.kd_dokter,reg_periksa.no_reg,reg_periksa.kd_pj,penjab.png_jawab,"+
                "ifnull((select maping_poli_bpjs.kd_poli_bpjs from maping_poli_bpjs where maping_poli_bpjs.kd_poli_rs=reg_periksa.kd_poli limit 1),'') as poli_bpjs "+
                "from reg_periksa inner join penjab on penjab.kd_pj=reg_periksa.kd_pj "+
                "where reg_periksa.no_rawat=? and reg_periksa.tgl_registrasi=curdate() and reg_periksa.kd_poli<>'IGDK'")) {
            ps.setString(1,norawat);
            try (ResultSet rs=ps.executeQuery()) {
                if(!rs.next()){
                    return true;
                }
                // awalan tiket dan kelompok cara bayar sama dengan aplikasi anjungan
                String kdpoli=rs.getString("kd_poli"),kddokter=rs.getString("kd_dokter"),noreg=rs.getString("no_reg");
                String kode=kdpoli.equals("U0026")?"LAK":rs.getString("poli_bpjs");
                if(kode.equals("")){
                    kode=kdpoli;
                }
                String carabayar="ASURANSI";
                if(rs.getString("kd_pj").equals("BPJ")){
                    carabayar="BPJS";
                }else if(rs.getString("kd_pj").equals("-")||rs.getString("png_jawab").toUpperCase().contains("UMUM")){
                    carabayar="UMUM";
                }
                String nomorpoli=noreg;
                try {
                    nomorpoli=String.format("%03d",Integer.parseInt(noreg.trim()));
                } catch (NumberFormatException e) {
                    System.out.println("Notifikasi : "+e);
                }
                return simpanLangsung(rs.getString("tgl_registrasi"),kdpoli,kddokter,kode,carabayar,noreg,
                    kode+"-"+(carabayar.equals("BPJS")?"B":"A")+nomorpoli,norawat,petugas,jalur);
            }
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
            return false;
        }
    }

    private boolean simpanLangsung(String tanggal,String kdpoli,String kddokter,String kode,String carabayar,String noreg,String notiketpoli,String norawat,String petugas,String jalur) throws SQLException {
        for(int coba=1;;coba++){
            int urut=ambilAngka(koneksi,"select ifnull(max(anjungan_antrean_poli.urut_fo),"+URUT_LANGSUNG+")+1 from side_db.anjungan_antrean_poli "+
                "where anjungan_antrean_poli.tanggal=? and anjungan_antrean_poli.kd_poli=? and anjungan_antrean_poli.kd_dokter=? and anjungan_antrean_poli.kategori_huruf=?",
                tanggal,kdpoli,kddokter,KATEGORI_LANGSUNG);
            try {
                return jalankan(koneksi,"insert into side_db.anjungan_antrean_poli (tanggal,kd_poli,kd_dokter,kode_poli,kategori_huruf,jalur,cara_bayar_detail,urut_fo,"+
                    "no_tiket_fo,no_reg_reserved,no_tiket_poli,no_rawat,status_fo,jam_dipanggil,petugas_fo,waktu_cetak) "+
                    "values(?,?,?,?,?,?,?,?,'',?,?,?,'DILAYANI',now(),?,now())",
                    tanggal,kdpoli,kddokter,kode,KATEGORI_LANGSUNG,jalur,carabayar,urut+"",noreg,notiketpoli,norawat,petugas)==1;
            } catch (SQLException e) {
                // urut dipakai petugas lain pada saat yang sama, ulangi dengan urut berikutnya
                if((e.getErrorCode()!=DATA_GANDA)||(coba>=MAKS_COBA)){
                    throw e;
                }
            }
        }
    }

    /**
     * Menyimpan registrasi tiket Onsite : insert reg_periksa dan menautkan tiket (no_rawat) dalam satu transaksi,
     * tiket lama yang me-reserve No.Reg ikut menghapus reserve antriloketcetak. Semua tersimpan atau tidak sama sekali,
     * sehingga tidak ada registrasi yang tidak tertaut ke tiket (aplikasi anjungan menolak Selesai FO bila no_rawat kosong).
     * @param registrasi 19 isian reg_periksa. No.Rawat diisi di sini. No.Reg = isi form (isNumber), kecuali tiket lama
     * yang No.Reg-nya tetap (reserve)
     * @param noregbooking No.Reg Booking Registrasi pasien hari ini (lihat bookingHariIni), kosong bila tidak memakai booking.
     * Bila diisi : No.Reg booking dipakai, booking menjadi Terdaftar, dan jalur tiket menjadi BOOKING dalam transaksi yang sama
     * @return no_rawat yang tersimpan, kosong bila gagal (alasan di getPesan())
     */
    public String simpan(TiketAnjungan tiket,String[] registrasi,String petugas,String noregbooking){
        String norawat="";
        pesan="";
        booking=(tiket.isNoRegTetap()||(noregbooking==null))?"":noregbooking.trim();
        noregterpakai=false;
        Connection khusus=null;
        boolean terkunci=false;
        try {
            khusus=SettingAnjungan.koneksiBaru();
            jalankan(khusus,"set session innodb_lock_wait_timeout=10");
            terkunci=ambilAngka(khusus,"select get_lock(?,?)",NAMA_LOCK,TUNGGU_LOCK+"")==1;
            if(!terkunci){
                pesan="Proses registrasi anjungan sedang sibuk, silahkan simpan lagi..!!";
            }else{
                khusus.setAutoCommit(false);
                for(int coba=1;norawat.equals("")&&pesan.equals("");coba++){
                    try {
                        norawat=simpanTransaksi(khusus,tiket,registrasi,petugas);
                    } catch (SQLException e) {
                        khusus.rollback();
                        // no_rawat dipakai DlgReg biasa yang tidak memakai lock, ulangi dengan nomor berikutnya
                        if((e.getErrorCode()!=DATA_GANDA)||(coba>=MAKS_COBA)){
                            throw e;
                        }
                    }
                }
                if(!norawat.equals("")){
                    simpanTrack(khusus,registrasi,norawat,noReg(tiket,registrasi));
                }
            }
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
            if(norawat.equals("")){
                pesan="Gagal menyimpan registrasi tiket "+tiket.notiketfo+", cek data registrasi sebelum mengulang..!!\n"+e.getMessage();
            }
        } finally{
            tutup(khusus,terkunci);
        }
        return norawat;
    }

    /**
     * Registrasi hari ini milik pasien di dokter + poli tiket yang tidak batal (mis. pasien MJKN / Website yang mengambil tiket Onsite).
     * @return {no_rawat, jalur asal (MJKN / WEBSITE / BOOKING / kosong), nomor tiket lain yang sudah tertaut (kosong bila belum), no_reg}, null bila tidak ada
     */
    public String[] registrasiHariIni(String norm,String kddokter,String kdpoli){
        try (PreparedStatement ps=koneksi.prepareStatement(
                "select reg_periksa.no_rawat,reg_periksa.no_reg,"+
                "if(exists(select 1 from referensi_mobilejkn_bpjs where referensi_mobilejkn_bpjs.no_rawat=reg_periksa.no_rawat),'MJKN',"+
                "if(exists(select 1 from side_db.reg_periksa_website as web where convert(web.no_rawat using latin1)=reg_periksa.no_rawat),'WEBSITE',"+
                "if(exists(select 1 from booking_registrasi where booking_registrasi.no_rkm_medis=reg_periksa.no_rkm_medis and booking_registrasi.tanggal_periksa=reg_periksa.tgl_registrasi "+
                "and booking_registrasi.kd_dokter=reg_periksa.kd_dokter and booking_registrasi.kd_poli=reg_periksa.kd_poli and booking_registrasi.status='Terdaftar'),'BOOKING',''))) as asal,"+
                "ifnull((select if(tiket.no_tiket_fo='',tiket.no_tiket_poli,tiket.no_tiket_fo) from side_db.anjungan_antrean_poli as tiket "+
                "where convert(tiket.no_rawat using latin1)=reg_periksa.no_rawat limit 1),'') as tiketlain "+
                "from reg_periksa where reg_periksa.tgl_registrasi=curdate() and reg_periksa.stts<>'Batal' "+
                "and reg_periksa.no_rkm_medis=? and reg_periksa.kd_dokter=? and reg_periksa.kd_poli=? order by reg_periksa.no_rawat limit 1")) {
            ps.setString(1,norm);
            ps.setString(2,kddokter);
            ps.setString(3,kdpoli);
            try (ResultSet rs=ps.executeQuery()) {
                if(rs.next()){
                    return new String[]{rs.getString("no_rawat"),rs.getString("asal"),rs.getString("tiketlain"),rs.getString("no_reg")};
                }
            }
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
        }
        return null;
    }

    /**
     * Booking Registrasi pasien hari ini di dokter + poli tiket yang belum didaftarkan (pasien booking yang mengambil tiket Onsite).
     * @return {no_reg, nama cara bayar booking}, null bila tidak ada
     */
    public String[] bookingHariIni(String norm,String kddokter,String kdpoli){
        try (PreparedStatement ps=koneksi.prepareStatement(
                "select booking_registrasi.no_reg,ifnull(penjab.png_jawab,ifnull(booking_registrasi.kd_pj,'')) as carabayar from booking_registrasi "+
                "left join penjab on penjab.kd_pj=booking_registrasi.kd_pj "+
                "where booking_registrasi.no_rkm_medis=? and booking_registrasi.tanggal_periksa=curdate() and booking_registrasi.kd_dokter=? "+
                "and booking_registrasi.kd_poli=? and booking_registrasi.status='Belum' and ifnull(booking_registrasi.no_reg,'')<>''")) {
            ps.setString(1,norm);
            ps.setString(2,kddokter);
            ps.setString(3,kdpoli);
            try (ResultSet rs=ps.executeQuery()) {
                if(rs.next()){
                    return new String[]{rs.getString("no_reg"),rs.getString("carabayar")};
                }
            }
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
        }
        return null;
    }

    /**
     * Menautkan tiket Onsite ke registrasi yang sudah ada (tanpa registrasi baru) : no_rawat diisi, status DILAYANI,
     * jalur diganti asal registrasinya (MJKN / WEBSITE / BOOKING) bila diketahui. Tiket lama dengan reserve ikut melepas reserve-nya.
     * @return true bila tertaut, alasan gagal di getPesan()
     */
    public boolean tautkan(TiketAnjungan tiket,String norawat,String noreg,String jalur,String petugas){
        pesan="";
        try {
            if(jalankan(koneksi,"update side_db.anjungan_antrean_poli set anjungan_antrean_poli.no_rawat=?,anjungan_antrean_poli.status_fo='DILAYANI',"+
                    "anjungan_antrean_poli.jalur=if(?='',anjungan_antrean_poli.jalur,?),"+ISI_NOREG+
                    "anjungan_antrean_poli.jam_dipanggil=ifnull(anjungan_antrean_poli.jam_dipanggil,now()),anjungan_antrean_poli.petugas_fo=? "+
                    "where anjungan_antrean_poli.id=? and anjungan_antrean_poli.no_rawat is null and anjungan_antrean_poli.tanggal=curdate() "+
                    "and anjungan_antrean_poli.status_fo in ('MENUNGGU','DIPANGGIL')",norawat,jalur,jalur,noreg,noreg,noreg,noreg,noreg,petugas,tiket.id+"")!=1){
                pesan="Tiket "+tiket.notiketfo+" sudah diproses meja lain atau sudah tertaut..!!";
                return false;
            }
            if(tiket.isNoRegTetap()){
                jalankan(koneksi,"delete from antriloketcetak where antriloketcetak.tanggal=curdate() and antriloketcetak.kd_poli=? "+
                    "and antriloketcetak.kd_dokter=? and antriloketcetak.nomor=? and antriloketcetak.asal='Baru'",tiket.kdpoli,tiket.kddokter,tiket.noreg);
            }
            return true;
        } catch (SQLException e) {
            System.out.println("Notifikasi : "+e);
            pesan=e.getErrorCode()==DATA_GANDA?"No.Rawat "+norawat+" sudah punya tiket anjungan lain..!!":"Gagal menautkan tiket "+tiket.notiketfo+" : "+e.getMessage();
            return false;
        }
    }

    /** Alasan simpan terakhir gagal. */
    public String getPesan(){
        return pesan;
    }

    /** true bila simpan terakhir gagal karena No.Reg dari form sudah dipakai registrasi lain (hitung ulang lalu simpan lagi). */
    public boolean isNoRegTerpakai(){
        return noregterpakai;
    }

    // No.Reg yang disimpan : milik tiket bila tetap (reserve lama), No.Reg booking bila memakai booking, selain itu hasil isNumber() di form
    private String noReg(TiketAnjungan tiket,String[] registrasi){
        if(tiket.isNoRegTetap()){
            return tiket.noreg;
        }
        return booking.equals("")?registrasi[0].trim():booking;
    }

    private String simpanTransaksi(Connection khusus,TiketAnjungan tiket,String[] registrasi,String petugas) throws SQLException {
        String noreg=noReg(tiket,registrasi);
        if(noreg.equals("")){
            khusus.rollback();
            pesan="No.Reg masih kosong, pilih dokter dan cara bayar lalu simpan lagi..!!";
            return "";
        }
        if(ambilAngka(khusus,"select count(*) from reg_periksa where reg_periksa.tgl_registrasi=? and reg_periksa.kd_dokter=? "+
                "and reg_periksa.kd_poli=? and reg_periksa.no_reg=?",tiket.tanggal,tiket.kddokter,tiket.kdpoli,noreg)>0){
            khusus.rollback();
            if(tiket.isNoRegTetap()){
                pesan="No.Reg "+noreg+" milik tiket "+tiket.notiketfo+" sudah dipakai registrasi lain..!!";
            }else if(!booking.equals("")){
                pesan="No.Reg booking "+noreg+" sudah dipakai registrasi lain, registrasi tidak disimpan.\nCek data booking dan registrasi pasien..!!";
            }else{
                noregterpakai=true;
                pesan="No.Reg "+noreg+" baru saja dipakai registrasi lain";
            }
            return "";
        }

        String awalan=tiket.tanggal.replace("-","/")+"/";
        // no_rawat di tiket ikut dihitung (unik di tabel tiket, registrasinya bisa saja sudah dihapus)
        int nomor=Math.max(
            ambilAngka(khusus,"select ifnull(max(convert(right(reg_periksa.no_rawat,6),signed)),0) from reg_periksa where reg_periksa.no_rawat like ?",awalan+"%"),
            ambilAngka(khusus,"select ifnull(max(convert(right(anjungan_antrean_poli.no_rawat,6),signed)),0) from side_db.anjungan_antrean_poli "+
                "where anjungan_antrean_poli.no_rawat like ?",awalan+"%"))+1;
        String norawat=awalan+String.format("%06d",nomor);

        String[] data=registrasi.clone();
        data[0]=noreg;
        data[1]=norawat;
        jalankan(khusus,"insert into reg_periksa values("+String.join(",",Collections.nCopies(data.length,"?"))+")",data);

        String jalur=booking.equals("")?"":"BOOKING";
        if(jalankan(khusus,"update side_db.anjungan_antrean_poli set anjungan_antrean_poli.no_rawat=?,anjungan_antrean_poli.status_fo='DILAYANI',"+
                "anjungan_antrean_poli.jalur=if(?='',anjungan_antrean_poli.jalur,?),"+
                ISI_NOREG+"anjungan_antrean_poli.jam_dipanggil=ifnull(anjungan_antrean_poli.jam_dipanggil,now()),"+
                "anjungan_antrean_poli.petugas_fo=? where anjungan_antrean_poli.id=? and anjungan_antrean_poli.no_rawat is null "+
                "and anjungan_antrean_poli.tanggal=curdate() and anjungan_antrean_poli.status_fo in ('MENUNGGU','DIPANGGIL')",
                norawat,jalur,jalur,noreg,noreg,noreg,noreg,noreg,petugas,tiket.id+"")!=1){
            khusus.rollback();
            // registrasi ikut dibatalkan, supaya tidak ada registrasi tanpa tiket
            String tertaut=ambilTeks(khusus,"select ifnull(anjungan_antrean_poli.no_rawat,'') from side_db.anjungan_antrean_poli where anjungan_antrean_poli.id=?",tiket.id+"");
            pesan=tertaut.equals("")?"Tiket "+tiket.notiketfo+" sudah diproses meja lain atau statusnya berubah, registrasi tidak disimpan..!!":
                "Tiket "+tiket.notiketfo+" sudah tertaut ke No.Rawat "+tertaut+", registrasi tidak disimpan..!!";
            return "";
        }

        if(!booking.equals("")){
            // booking ikut menjadi Terdaftar (seperti tombol Regist di Booking Registrasi), gagal berarti sudah didaftarkan petugas lain
            if(jalankan(khusus,"update booking_registrasi set booking_registrasi.status='Terdaftar' where booking_registrasi.no_rkm_medis=? "+
                    "and booking_registrasi.tanggal_periksa=? and booking_registrasi.kd_dokter=? and booking_registrasi.kd_poli=? "+
                    "and booking_registrasi.status='Belum' and booking_registrasi.no_reg=?",registrasi[5],tiket.tanggal,tiket.kddokter,tiket.kdpoli,noreg)!=1){
                khusus.rollback();
                pesan="Booking Registrasi pasien sudah didaftarkan atau berubah, registrasi tidak disimpan. Silahkan simpan lagi..!!";
                return "";
            }
            jalankan(khusus,"update skdp_bpjs set skdp_bpjs.status='Sudah Periksa' where skdp_bpjs.no_rkm_medis=? and skdp_bpjs.tanggal_datang=?",registrasi[5],tiket.tanggal);
        }

        if(tiket.isNoRegTetap()){
            // tiket lama : reserve No.Reg di antriloketcetak dilepas karena sudah menjadi registrasi
            jalankan(khusus,"delete from antriloketcetak where antriloketcetak.tanggal=curdate() and antriloketcetak.kd_poli=? "+
                "and antriloketcetak.kd_dokter=? and antriloketcetak.nomor=? and antriloketcetak.asal='Baru'",tiket.kdpoli,tiket.kddokter,noreg);
        }
        khusus.commit();
        return norawat;
    }

    /** Pencatatan trackersql seperti sekuel.menyimpantf2. */
    private void simpanTrack(Connection khusus,String[] registrasi,String norawat,String noreg){
        if(koneksiDB.AKTIFKANTRACKSQL().equals("yes")){
            try {
                String[] data=registrasi.clone();
                data[0]=noreg;
                data[1]=norawat;
                jalankan(khusus,"insert into trackersql values(now(),?,?)",
                    akses.getalamatip()+" insert into reg_periksa values(|"+String.join("|",data)+")",akses.getkode());
                khusus.commit();
            } catch (Exception e) {
                System.out.println("Notifikasi : "+e);
            }
        }
    }

    private int jalankan(Connection khusus,String sql,String... parameter) throws SQLException {
        try (PreparedStatement ps=khusus.prepareStatement(sql)) {
            for(int i=0;i<parameter.length;i++){
                ps.setString(i+1,parameter[i]);
            }
            return ps.executeUpdate();
        }
    }

    private String ambilTeks(Connection khusus,String sql,String... parameter) throws SQLException {
        try (PreparedStatement ps=khusus.prepareStatement(sql)) {
            for(int i=0;i<parameter.length;i++){
                ps.setString(i+1,parameter[i]);
            }
            try (ResultSet rs=ps.executeQuery()) {
                return rs.next()?rs.getString(1):"";
            }
        }
    }

    private int ambilAngka(Connection khusus,String sql,String... parameter) throws SQLException {
        try (PreparedStatement ps=khusus.prepareStatement(sql)) {
            for(int i=0;i<parameter.length;i++){
                ps.setString(i+1,parameter[i]);
            }
            try (ResultSet rs=ps.executeQuery()) {
                return rs.next()?rs.getInt(1):0;
            }
        }
    }

    private void tutup(Connection khusus,boolean terkunci){
        if(khusus!=null){
            try {
                // transaksi yang belum selesai dibatalkan sebelum lock dilepas
                if(!khusus.getAutoCommit()){
                    khusus.rollback();
                    khusus.setAutoCommit(true);
                }
                if(terkunci){
                    ambilAngka(khusus,"select release_lock(?)",NAMA_LOCK);
                }
            } catch (Exception e) {
                System.out.println("Notifikasi : "+e);
            }
            try {
                // menutup koneksi juga melepas lock bila perintah di atas gagal
                khusus.close();
            } catch (Exception e) {
                System.out.println("Notifikasi : "+e);
            }
        }
    }
}
