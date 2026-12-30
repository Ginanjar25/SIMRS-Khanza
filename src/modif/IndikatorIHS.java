package modif;

import fungsi.koneksiDB;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.HashMap;
import java.util.Map;
import javax.swing.AbstractButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.JTextComponent;

/**
 * Status SATUSEHAT di form registrasi, dua chip : IHS pasien, dan Encounter bila registrasi hari ini dipilih.
 * Tombol yang diberikan ke pasang() dinonaktifkan selama Encounter belum terkirim (Bridging SEP tidak lagi
 * dikunci : di loket SEP dibuat sebelum cetak barcode). Pasien ber-NIK yang belum ada di SATUSEHAT didaftarkan
 * otomatis di latar; pengiriman Encounter dilakukan tombol cetak barcode RM. Klik chip IHS yang bertanda panah untuk memperbaiki, klik chip lain
 * untuk memeriksa ulang.
 */
public class IndikatorIHS {
    private static final Color HIJAU=new Color(27,158,75),KUNING=new Color(242,183,5),
                               MERAH=new Color(217,48,37),ABU=new Color(140,140,140),BIRU=new Color(37,99,235);
    //status IHS pasien yang sedang tampil, dipakai untuk menentukan status Encounter
    private static final int IHS_DICEK=0,IHS_SIAP=1,IHS_BELUM=2,IHS_GANGGUAN=3;
    //pendaftaran IHS otomatis, dipakai bersama form Registrasi dan IGD (hanya diakses di EDT) :
    //No.RM yang sedang didaftarkan, dan sidik data pasien yang ditolak SATUSEHAT -> alasannya
    private static final java.util.Set<String> SEDANG_DAFTAR=new java.util.HashSet<>();
    private static final Map<String,String> DITOLAK=new HashMap<>();
    private final EncounterTPP encounter=new EncounterTPP();
    private final IhsPasienCache cacheIhs=new IhsPasienCache();
    private final PantauIgdIhs pantauIgd=new PantauIgdIhs();
    //simpan IGD yang baru lolos tanpa IHS siap, dicatat ke pantau setelah registrasi benar-benar tersimpan
    private boolean igdTanpaIhs=false;
    //status tombol sebelum dikunci (mis. dari hak akses), dikembalikan saat dibuka
    private final Map<AbstractButton,Boolean> semula=new HashMap<>();
    private AbstractButton[] tombol;
    private JTextComponent noRawat;
    private final Connection koneksi=koneksiDB.condb();
    private final widget.Label judul=new widget.Label();
    private final Chip chipIhs=new Chip(),chipEncounter=new Chip();
    private JTextComponent noRm,nmPasien;
    //pasien + registrasi yang sedang ditampilkan, supaya jawaban yang terlambat untuk pasien lain diabaikan
    private String sedang="";
    //registrasi hari ini yang sedang ditampilkan, null bila tidak ada
    private EncounterTPP.Data dataEncounter;
    private int statusIhs=IHS_DICEK;
    private boolean terpasang=false;
    //baris status sedang diberi tempat di panel input (mengikuti sakelar setting_encounter_tpp)
    private boolean barisTampil=false;
    private Runnable saatTinggiBerubah;

    /** Tinggi tambahan panel input untuk baris status, 0 bila fitur tidak aktif. */
    public int tinggiBaris(){
        return (terpasang&&barisTampil)?28:0;
    }

    /** Dijalankan saat sakelar berubah sehingga tinggi baris status berubah; form mengatur ulang tinggi panel input. */
    public void saatTinggiBerubah(Runnable r){
        saatTinggiBerubah=r;
    }

    /**
     * Menyamakan baris status dengan sakelar : sakelar dinyalakan/dimatikan saat form terbuka langsung terlihat
     * (tinggi panel ikut berubah) tanpa menutup form.
     * @return sakelar aktif.
     */
    private boolean ikutiSakelar(){
        boolean aktif=EncounterTPP.aktif();
        if(aktif!=barisTampil){
            barisTampil=aktif;
            if(saatTinggiBerubah!=null){
                saatTinggiBerubah.run();
            }
        }
        return aktif;
    }

    /**
     * @param x,y posisi baris status di form; label "SATUSEHAT :" mengikuti gaya label form (lebar 70).
     */
    public void pasang(Container form,final JTextComponent noRm,JTextComponent nmPasien,JTextComponent noRawat,
            int x,int y,AbstractButton... tombol){
        //selalu dipasang walau sakelar mati, supaya lampu muncul begitu sakelar dinyalakan tanpa menutup form
        terpasang=true;
        barisTampil=EncounterTPP.aktif();
        this.noRm=noRm;
        this.nmPasien=nmPasien;
        this.noRawat=noRawat;
        this.tombol=tombol;
        judul.setText("SATUSEHAT :");
        judul.setVisible(false);
        form.add(judul);
        judul.setBounds(x,y,70,23);
        form.add(chipIhs);
        chipIhs.setBounds(x+74,y,230,23);
        form.add(chipEncounter);
        chipEncounter.setBounds(x+310,y,340,23);
        chipIhs.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                boolean diperbaiki=chipIhs.panah&&DlgQuickFixIHSTPP.buka(chipIhs,noRm.getText().trim());
                periksa();
                //IHS baru terbit untuk registrasi yang sedang dibuka : Encounter langsung dikirim di belakang layar
                if(diperbaiki&&dataEncounter!=null){
                    encounter.kirimLatar(dataEncounter.kunjungan.noRawat);
                }
            }
        });
        chipEncounter.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                periksa();
            }
        });
        //ditunda sebentar supaya tidak mengecek di setiap ketikan
        final Timer jeda=new Timer(500,new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                periksa();
            }
        });
        jeda.setRepeats(false);
        DocumentListener berubah=new DocumentListener() {
            private void ulang(){
                sedang="";
                sembunyikan();
                jeda.restart();
            }
            @Override
            public void insertUpdate(DocumentEvent e) { ulang(); }
            @Override
            public void removeUpdate(DocumentEvent e) { ulang(); }
            @Override
            public void changedUpdate(DocumentEvent e) { ulang(); }
        };
        noRm.getDocument().addDocumentListener(berubah);
        nmPasien.getDocument().addDocumentListener(berubah);
        noRawat.getDocument().addDocumentListener(berubah);
        //Registrasi dan IGD sama-sama terdaftar; form yang sedang tidak tampil (mis. sudah ditutup) dilewati
        final Container formIni=form;
        EncounterTPP.saatSelesai(new Runnable() {
            @Override
            public void run() {
                if(formIni.isShowing()){
                    periksa();
                }
            }
        });
        //sakelar diubah dari PC lain : diikuti paling lambat sekitar satu menit (nilai sakelar di-cache 30 detik)
        Timer sakelar=new Timer(30000,new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if(formIni.isShowing()&&(ikutiSakelar()!=judul.isVisible())){
                    periksa();
                }
            }
        });
        sakelar.start();
    }

    /**
     * Dipanggil tepat sebelum registrasi disimpan : bila IHS pasien belum siap (NIK salah, belum ada di
     * SATUSEHAT, bayi tanpa NIK), Perbaikan IHS dibuka dulu. Penahanan simpan ada di {@link #bolehSimpan}.
     * Pasien yang memang boleh lolos (IGD, bayi tanpa NIK) tidak dibuka dialognya, perbaikan lewat klik lampu IHS.
     */
    public void perbaikiSebelumSimpan(String kdPoli){
        if(!terpasang||!EncounterTPP.aktif()||kdPoli.equals("IGDK")||bayiTanpaNik(noRm.getText().trim())
                ||EncounterTPP.wnaTanpaNik(nmPasien.getText(),nikPasien(noRm.getText().trim()))){
            return;
        }
        //sudah diotorisasi supervisor/IT untuk pasien ini hari ini : tidak perlu membuka perbaikan lagi
        if(chipIhs.panah&&chipIhs.isVisible()&&!encounter.pasienDiotorisasi(noRm.getText().trim())){
            DlgQuickFixIHSTPP.buka(chipIhs,noRm.getText().trim());
            periksa();
        }
    }

    /**
     * Registrasi hanya boleh disimpan bila IHS pasien sudah terbit. Pengecualian sama dengan Lanjut Encounter :
     * pasien IGD, bayi yang belum ber-NIK, dan SATUSEHAT sedang tidak terhubung. Fitur mati : selalu boleh.
     * Dipanggil setelah {@link #perbaikiSebelumSimpan}, jadi hasil perbaikan sudah ikut terhitung.
     * @return false bila simpan harus dibatalkan, alasannya sudah ditampilkan ke petugas.
     */
    public boolean bolehSimpan(String kdPoli){
        igdTanpaIhs=false;
        if(!terpasang||!EncounterTPP.aktif()){
            return true;
        }
        String rm=noRm.getText().trim();
        if(rm.equals("")){
            return true; //validasi pasien kosong ada di form
        }
        String nik="";
        boolean bayi=false;
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select ifnull(no_ktp,'') as nik,ifnull(timestampdiff(year,tgl_lahir,curdate()),1) as umur from pasien where no_rkm_medis=?")){
            ps.setString(1,rm);
            try(ResultSet rs=ps.executeQuery()){
                if(!rs.next()){
                    return true;
                }
                nik=rs.getString("nik").trim();
                bayi=rs.getInt("umur")<1;
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
            return true; //gagal memeriksa tidak boleh menahan pendaftaran
        }
        if(EncounterTPP.wnaTanpaNik(nmPasien.getText(),nik)){
            return true; //WNA belum punya jalur IHS
        }
        boolean lampuPasienIni=sedang.startsWith(rm+"|");
        if(!cacheIhs.ihsBerlaku(rm,nik).equals("")||(lampuPasienIni&&statusIhs==IHS_SIAP)){
            return true;
        }
        if(kdPoli.equals("IGDK")){
            igdTanpaIhs=true; //boleh simpan, tetapi wajib tuntas dalam batas waktu (lihat sesudahSimpan)
            return true;
        }
        if((bayi&&!nik.matches("\\d{16}"))||(lampuPasienIni&&statusIhs==IHS_GANGGUAN)){
            return true;
        }
        //izin supervisor/IT untuk pasien ini hari ini (get IHS dan percobaan input IHS sudah gagal)
        if(encounter.pasienDiotorisasi(rm)){
            return true;
        }
        String sebab;
        if(lampuPasienIni&&statusIhs==IHS_DICEK){
            sebab="IHS pasien masih dicek/didaftarkan ke SATUSEHAT. Tunggu sebentar sampai lampu IHS berubah, lalu klik Simpan lagi.";
        }else if(!nik.matches("\\d{16}")){
            sebab="NIK pasien kosong atau bukan 16 digit, sehingga IHS tidak bisa terbit.\nKlik lampu IHS (merah) untuk memperbaiki NIK.";
        }else{
            sebab="Pasien dengan NIK "+nik+" belum terdaftar di SATUSEHAT (IHS belum terbit).\nKlik lampu IHS (kuning) untuk mendaftarkan pasien atau memperbaiki NIK.";
        }
        System.out.println("IndikatorIHS: simpan registrasi ditahan, IHS belum terbit rm="+rm+" petugas="+fungsi.akses.getkode());
        if(lampuPasienIni&&statusIhs==IHS_DICEK){
            JOptionPane.showMessageDialog(null,"Registrasi belum bisa disimpan.\n\n"+sebab,"IHS pasien belum terbit",JOptionPane.WARNING_MESSAGE);
            return false;
        }
        //petugas mengajukan otorisasi, menunggu persetujuan lalu klik Simpan lagi
        encounter.mintaOtorisasiIhs(chipIhs,rm,"Registrasi belum bisa disimpan. "+sebab.replace('\n',' '));
        return false;
    }

    /** Alasan pengiriman Encounter terakhir yang gagal di PC ini, kosong bila belum pernah dicoba. */
    private String gagalTerakhir(String nomor){
        EncounterSatuSehat.Hasil lama=encounter.hasilTerakhir(nomor);
        return ((lama!=null)&&!lama.isTerbit())?" Kirim Encounter terakhir gagal: "+lama.pesan:"";
    }

    private String nikPasien(String rm){
        try(PreparedStatement ps=koneksi.prepareStatement("select ifnull(no_ktp,'') from pasien where no_rkm_medis=?")){
            ps.setString(1,rm);
            try(ResultSet rs=ps.executeQuery()){
                return rs.next()?rs.getString(1):"";
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
            return "";
        }
    }

    /** Pasien umur kurang dari 1 tahun dengan NIK kosong / bukan 16 digit, boleh lolos simpan tanpa IHS. */
    private boolean bayiTanpaNik(String rm){
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select ifnull(no_ktp,''),ifnull(timestampdiff(year,tgl_lahir,curdate()),1) from pasien where no_rkm_medis=?")){
            ps.setString(1,rm);
            try(ResultSet rs=ps.executeQuery()){
                return rs.next()&&(rs.getInt(2)<1)&&!rs.getString(1).trim().matches("\\d{16}");
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
            return false;
        }
    }

    /**
     * Dipanggil setelah registrasi berhasil tersimpan : registrasi IGD yang lolos tanpa IHS siap dicatat di pantau
     * (batas 30 menit), supaya NIK/IHS dan Encounter-nya ditagih sampai tuntas.
     */
    public void sesudahSimpan(String noRawat){
        if(igdTanpaIhs){
            igdTanpaIhs=false;
            pantauIgd.catat(noRawat,noRm.getText().trim());
        }
    }

    private void sembunyikan(){
        judul.setVisible(false);
        chipIhs.setVisible(false);
        chipEncounter.setVisible(false);
    }

    private void periksa(){
        final String rm=noRm.getText().trim();
        //sakelar dimatikan saat form terbuka : lampu hilang dan tombol yang dikunci dibuka lagi
        if(!ikutiSakelar()){
            sedang="";
            buka();
            sembunyikan();
            return;
        }
        if(rm.equals("")||nmPasien.getText().trim().equals("")){
            buka();
            sembunyikan();
            return;
        }
        String nikDibaca="";
        boolean bayi=false;
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select ifnull(no_ktp,'') as nik,ifnull(timestampdiff(year,tgl_lahir,curdate()),1) as umur from pasien where no_rkm_medis=?")){
            ps.setString(1,rm);
            try(ResultSet rs=ps.executeQuery()){
                if(!rs.next()){
                    buka();
                    sembunyikan();
                    return;
                }
                nikDibaca=rs.getString("nik").trim();
                bayi=rs.getInt("umur")<1;
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
            sembunyikan();
            return;
        }
        final String nik=nikDibaca,kunci=rm+"|"+nikDibaca+"|"+noRawat.getText().trim();
        sedang=kunci;
        dataEncounter=bacaEncounter(noRawat.getText().trim(),rm);
        judul.setVisible(true);
        //IHS yang pernah ditemukan/didaftarkan untuk NIK ini dipakai langsung tanpa bertanya ke SATUSEHAT
        String tersimpan=cacheIhs.ihsBerlaku(rm,nik);
        if(!tersimpan.equals("")){
            tampilIhs(IHS_SIAP,HIJAU,"IHS Siap",tersimpan,"IHS "+tersimpan+(nik.matches("\\d{16}")?"":" (bayi, terdaftar dengan NIK ibu)"),false);
            return;
        }
        if(!nik.matches("\\d{16}")){
            cacheIhs.simpan(rm,"",nik.equals("-")?"":nik,"",IhsPasienCache.INVALID_NIK,IhsPasienCache.CARI_NIK);
            tampilIhs(IHS_BELUM,MERAH,bayi?"Bayi tanpa NIK":"NIK salah","klik untuk perbaiki",
                    "NIK di data pasien kosong atau bukan 16 digit. Klik untuk memperbaiki.",true);
            return;
        }
        tampilIhs(IHS_DICEK,ABU,"Cek IHS...","",
                "Sedang mengecek ke SATUSEHAT.",false);
        new SwingWorker<String,Void>() {
            @Override
            protected String doInBackground() throws Exception {
                return EncounterTPP.satuSehat().cariIhsPasien(nik);
            }
            @Override
            protected void done() {
                if(!kunci.equals(sedang)){
                    return;
                }
                try{
                    String ihs=get();
                    cacheIhs.simpan(rm,ihs,nik,"",ihs.equals("")?IhsPasienCache.NO_PAT_IHS:IhsPasienCache.VERIFIED,IhsPasienCache.CARI_NIK);
                    if(ihs.equals("")){
                        daftarOtomatis(rm,nik,kunci);
                    }else{
                        tampilIhs(IHS_SIAP,HIJAU,"IHS Siap",ihs,"IHS "+ihs,false);
                    }
                }catch(Exception e){
                    System.out.println("Notifikasi : "+e);
                    tampilIhs(IHS_GANGGUAN,ABU,"IHS gagal dicek","klik cek ulang",
                            "SATUSEHAT tidak terhubung. Klik untuk cek ulang.",false);
                }
            }
        }.execute();
    }

    /**
     * Pasien ber-NIK 16 digit yang belum ada di SATUSEHAT langsung didaftarkan di latar (POST /Patient) dengan
     * nama, tgl lahir, jenis kelamin dan alamat pasien. Bila ditolak (mis. data tidak cocok Dukcapil, alamat tidak
     * terpetakan) chip kuning menampilkan alasannya dan Perbaikan IHS dibuka seperti biasa; data yang sama tidak
     * dicoba lagi sampai data pasien diubah.
     */
    private void daftarOtomatis(final String rm,final String nik,final String kunci){
        final EncounterSatuSehat.PasienBaru p=new EncounterSatuSehat.PasienBaru();
        final String[] wilayah;
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select pasien.nm_pasien,ifnull(pasien.tgl_lahir,'') as tgl_lahir,pasien.jk,ifnull(pasien.alamat,'') as alamat,"
                +"ifnull(propinsi.nm_prop,'') as nm_prop,ifnull(kabupaten.nm_kab,'') as nm_kab,ifnull(kecamatan.nm_kec,'') as nm_kec,ifnull(kelurahan.nm_kel,'') as nm_kel "
                +"from pasien left join propinsi on propinsi.kd_prop=pasien.kd_prop left join kabupaten on kabupaten.kd_kab=pasien.kd_kab "
                +"left join kecamatan on kecamatan.kd_kec=pasien.kd_kec left join kelurahan on kelurahan.kd_kel=pasien.kd_kel "
                +"where pasien.no_rkm_medis=?")){
            ps.setString(1,rm);
            try(ResultSet rs=ps.executeQuery()){
                if(!rs.next()){
                    belumAdaIhs(nik,"");
                    return;
                }
                p.nik=nik;
                p.nama=rs.getString("nm_pasien");
                p.tglLahir=rs.getString("tgl_lahir");
                p.jk=rs.getString("jk");
                p.alamat=rs.getString("alamat");
                wilayah=new String[]{rs.getString("nm_prop"),rs.getString("nm_kab"),rs.getString("nm_kec"),rs.getString("nm_kel")};
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
            belumAdaIhs(nik,"");
            return;
        }
        if(p.tglLahir.length()!=10){
            belumAdaIhs(nik,"Tgl.Lahir pasien belum diisi.");
            return;
        }
        //sidik data pasien : pendaftaran yang pernah ditolak tidak diulang sebelum datanya diperbaiki
        final String sidik=nik+"|"+p.nama+"|"+p.tglLahir+"|"+p.jk+"|"+p.alamat+"|"+String.join("|",wilayah);
        String alasan=DITOLAK.get(sidik);
        if(alasan!=null){
            belumAdaIhs(nik,alasan);
            return;
        }
        if(!SEDANG_DAFTAR.add(rm)){
            tampilIhs(IHS_DICEK,ABU,"Mendaftarkan IHS...","",
                    "NIK belum terdaftar di SATUSEHAT, pasien sedang didaftarkan otomatis.",false);
            return;
        }
        tampilIhs(IHS_DICEK,ABU,"Mendaftarkan IHS...","",
                "NIK belum terdaftar di SATUSEHAT, pasien sedang didaftarkan otomatis.",false);
        new SwingWorker<String,Void>() {
            private boolean baru=false;
            @Override
            protected String doInBackground() throws Exception {
                EncounterSatuSehat satuSehat=EncounterTPP.satuSehat();
                //bisa sudah didaftarkan komputer lain sementara itu
                String ihs=satuSehat.cariIhsPasien(nik);
                if(!ihs.equals("")){
                    return ihs;
                }
                String[] bps=WilayahIyem.kodeBps(wilayah[0],wilayah[1],wilayah[2],wilayah[3]);
                String[] kode=(bps==null)?null:satuSehat.kodeKemendagri(bps);
                if(kode==null){
                    throw new EncounterSatuSehat.DataDitolak("Alamat pasien tidak ditemukan di referensi wilayah : "
                            +wilayah[3]+", "+wilayah[2]+", "+wilayah[1]+", "+wilayah[0]+".");
                }
                p.kdProvinsi=kode[0];
                p.kdKota=kode[1];
                p.kdKecamatan=kode[2];
                p.kdKelurahan=kode[3];
                baru=true;
                return satuSehat.daftarPasien(p);
            }
            @Override
            protected void done() {
                SEDANG_DAFTAR.remove(rm);
                try{
                    String ihs=get();
                    cacheIhs.simpan(rm,ihs,nik,"",IhsPasienCache.VERIFIED,baru?IhsPasienCache.DAFTAR_RS:IhsPasienCache.CARI_NIK);
                    System.out.println("IndikatorIHS: pasien "+rm+(baru?" didaftarkan otomatis":" sudah terdaftar")+", IHS "+ihs);
                    if(kunci.equals(sedang)){
                        tampilIhs(IHS_SIAP,HIJAU,"IHS Siap",ihs,"IHS "+ihs+(baru?" (didaftarkan otomatis)":""),false);
                    }
                    //form registrasi/IGD lain yang menampilkan pasien ini ikut diperbarui
                    EncounterTPP.kabariSakelar();
                }catch(Exception e){
                    Throwable sebab=(e instanceof java.util.concurrent.ExecutionException)&&(e.getCause()!=null)?e.getCause():e;
                    if(sebab instanceof EncounterSatuSehat.DataDitolak){
                        DITOLAK.put(sidik,sebab.getMessage());
                        System.out.println("IndikatorIHS: pendaftaran otomatis pasien "+rm+" ditolak : "+sebab.getMessage());
                        if(kunci.equals(sedang)){
                            belumAdaIhs(nik,sebab.getMessage());
                        }
                    }else{
                        System.out.println("Notifikasi : "+sebab);
                        if(kunci.equals(sedang)){
                            tampilIhs(IHS_GANGGUAN,ABU,"IHS gagal didaftarkan","klik cek ulang",
                                    "SATUSEHAT tidak terhubung saat mendaftarkan pasien. Klik untuk cek ulang.",false);
                        }
                    }
                }
            }
        }.execute();
    }

    /** Chip kuning "Belum ada IHS", klik untuk Perbaikan IHS. @param alasan penolakan pendaftaran otomatis, kosong bila tidak ada. */
    private void belumAdaIhs(String nik,String alasan){
        tampilIhs(IHS_BELUM,KUNING,"Belum ada IHS","klik untuk perbaiki",
                "NIK "+nik+" tidak ditemukan di SATUSEHAT"
                +(alasan.equals("")?".":" dan pendaftaran otomatis ditolak : "+alasan)
                +" Klik untuk memperbaiki NIK atau data pasien.",true);
    }

    /** @return registrasi hari ini milik pasien yang tampil, null bila cukup status IHS pasien. */
    private EncounterTPP.Data bacaEncounter(String nomor,String rm){
        EncounterTPP.Data data=null;
        try{
            data=encounter.baca(nomor);
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
        }
        //No.Rawat bisa masih milik baris yang dipilih sebelumnya saat petugas mengisi pasien lain
        if((data==null)||!data.kunjungan.noRm.equals(rm)||!EncounterTPP.berlaku(data)){
            buka();
            return null;
        }
        if(data.idEncounter.equals("")){
            kunci("Encounter belum terkirim. Klik Cetak Barcode RM dulu.");
        }else{
            buka();
        }
        return data;
    }

    private void tampilIhs(int status,Color warna,String teks,String rincian,String keterangan,boolean bisaDiperbaiki){
        statusIhs=status;
        chipIhs.tampil(warna,teks,rincian,keterangan,bisaDiperbaiki,status==IHS_DICEK);
        tampilEncounter();
    }

    /**
     * Status Encounter registrasi hari ini, digabung dengan status IHS : Encounter hanya bisa terbit bila IHS
     * pasien siap, kecuali IGD dan bayi tanpa NIK yang boleh lanjut dengan konfirmasi saat cetak.
     */
    private void tampilEncounter(){
        EncounterTPP.Data data=dataEncounter;
        if(data==null){
            chipEncounter.setVisible(false);
            return;
        }
        String nomor=data.kunjungan.noRawat;
        if(!data.idEncounter.equals("")){
            pantauIgd.tuntaskan(nomor);
            chipEncounter.tampil(HIJAU,"Encounter OK",data.idEncounter,"ID Encounter "+data.idEncounter,false,false);
            return;
        }
        //supervisor/IT sudah mengizinkan No.Rawat ini dilanjutkan tanpa Encounter : tombol yang dikunci dibuka lagi
        if(encounter.diotorisasi(nomor)){
            buka();
            chipEncounter.tampil(KUNING,"Dilanjutkan (otorisasi)","Encounter tidak terbit",
                    "Supervisor/IT mengizinkan No.Rawat ini dilanjutkan tanpa Encounter SATUSEHAT. Rincian ada di tabel otorisasi_encounter_satusehat.",false,false);
            return;
        }
        if(encounter.sedangDikirim(nomor)){
            chipEncounter.tampil(ABU,"Mengirim Encounter...","","Encounter sedang dikirim ke SATUSEHAT.",false,true);
            return;
        }
        //IGD disimpan tanpa IHS : tagih sampai IHS dan Encounter tuntas dalam batas waktu
        PantauIgdIhs.Status pantau=data.kunjungan.kdPoli.equals("IGDK")?pantauIgd.belumTuntas(nomor):null;
        if(pantau!=null){
            String sisa=pantau.lewat()?"lewat "+(pantau.menitBerlalu-pantau.batasMenit)+" mnt":"sisa "+pantau.sisa()+" mnt";
            chipEncounter.tampil(pantau.lewat()?MERAH:KUNING,"IGD belum tuntas",sisa,
                    "Pasien IGD disimpan tanpa IHS. Keluarga wajib menuntaskan NIK/IHS dan Encounter di loket TPP dalam "
                    +pantau.batasMenit+" menit sejak registrasi ("+sisa+")."+gagalTerakhir(nomor)+" Klik untuk cek ulang.",false,pantau.lewat());
            return;
        }
        OtorisasiEncounter.Permintaan minta=encounter.permintaanOtorisasi(nomor);
        if((minta!=null)&&minta.status.equals("MENUNGGU")){
            kunci("Menunggu otorisasi supervisor/IT. "+minta.pesanGagal);
            chipEncounter.tampil(KUNING,"Menunggu otorisasi","diajukan "+minta.waktuDiminta.substring(11,16),
                    "Permintaan otorisasi menunggu supervisor/IT (tombol Otorisasi di Registrasi). Klik untuk cek ulang setelah disetujui.",false,false);
            return;
        }
        EncounterSatuSehat.Hasil lama=encounter.hasilTerakhir(nomor);
        if((lama!=null)&&!lama.isTerbit()){
            kunci("Encounter belum terkirim. "+lama.pesan);
            chipEncounter.tampil(lama.gangguan?KUNING:MERAH,"Encounter gagal",lama.pesan,
                    lama.pesan+" Perbaiki lalu Cetak Barcode RM lagi. Klik untuk cek ulang.",false,false);
            return;
        }
        //sama dengan EncounterTPP.bolehLanjut : IGD, atau bayi yang belum ber-NIK
        boolean bayiTanpaNik=data.bayi&&!data.kunjungan.nikPasien.trim().matches("\\d{16}");
        boolean wna=EncounterTPP.wnaTanpaNik(data.kunjungan.nmPasien,data.kunjungan.nikPasien);
        boolean pengecualian=data.kunjungan.kdPoli.equals("IGDK")||bayiTanpaNik||wna;
        //syarat di luar IHS pasien yang tidak perlu bertanya ke SATUSEHAT diperiksa lebih dulu
        String kurang=EncounterSatuSehat.syaratKurang(data.kunjungan);
        if(!kurang.equals("")){
            String ringkas=kurang.startsWith("Dokter")?"dokter belum dipilih":
                    kurang.startsWith("NIK dokter")?"NIK dokter belum valid":"unit belum dipetakan ke Lokasi";
            chipEncounter.tampil(MERAH,"Encounter tertahan",ringkas,kurang,false,false);
            return;
        }
        if(statusIhs==IHS_SIAP){
            periksaDokter(data);
        }else if(statusIhs==IHS_BELUM){
            if(pengecualian){
                chipEncounter.tampil(KUNING,"Encounter tertahan","bisa lanjut dengan konfirmasi",
                        "IHS pasien belum siap. "+(bayiTanpaNik?"Bayi tanpa NIK":(wna?"Pasien WNA":"Pasien IGD"))+" boleh dilanjutkan dengan konfirmasi saat Cetak Barcode RM, tetapi Encounter tidak terbit.",false,false);
            }else{
                chipEncounter.tampil(MERAH,"Encounter tertahan","perbaiki IHS dulu",
                        "Encounter tidak bisa terbit sebelum IHS pasien siap. Perbaiki lewat chip IHS di sebelah kiri.",false,false);
            }
        }else if(statusIhs==IHS_GANGGUAN){
            chipEncounter.tampil(KUNING,"Belum dikirim","SATUSEHAT tidak terhubung",
                    "SATUSEHAT tidak terhubung. Saat Cetak Barcode RM petugas diminta konfirmasi untuk lanjut.",false,false);
        }else{
            chipEncounter.tampil(ABU,"Belum dikirim","","Menunggu hasil cek IHS.",false,false);
        }
    }

    /**
     * Langkah terakhir sebelum "Siap dikirim" : setting SATUSEHAT PC ini dan dokter registrasi harus terdaftar
     * sebagai Practitioner di SATUSEHAT. IHS dokter yang ditemukan disimpan, jadi biasanya tanpa menunggu.
     */
    private void periksaDokter(EncounterTPP.Data data){
        final EncounterSatuSehat satuSehat=EncounterTPP.satuSehat();
        if(!satuSehat.settingLengkap()){
            chipEncounter.tampil(KUNING,"Belum dikirim","setting SATUSEHAT PC belum lengkap",
                    "Setting SATUSEHAT di PC ini belum lengkap. Laporkan ke IT.",false,false);
            return;
        }
        final String kunci=sedang,nikDokter=data.kunjungan.nikDokter.trim(),nmDokter=data.kunjungan.nmDokter;
        chipEncounter.tampil(ABU,"Cek syarat...","","Mengecek dokter "+nmDokter+" di SATUSEHAT.",false,true);
        new SwingWorker<String,Void>() {
            @Override
            protected String doInBackground() throws Exception {
                return satuSehat.cariIhsDokter(nikDokter);
            }
            @Override
            protected void done() {
                if(!kunci.equals(sedang)){
                    return;
                }
                try{
                    if(get().equals("")){
                        chipEncounter.tampil(MERAH,"Encounter tertahan","dokter belum terdaftar di SATUSEHAT",
                                "NIK dokter "+nmDokter+" tidak ditemukan sebagai Practitioner di SATUSEHAT. Laporkan ke IT.",false,false);
                    }else{
                        chipEncounter.tampil(BIRU,"Siap dikirim","tekan Cetak Barcode RM",
                                "IHS pasien, dokter dan lokasi unit sudah siap. Encounter dikirim saat tombol Cetak Barcode RM / RM Rajal ditekan.",false,false);
                    }
                }catch(Exception e){
                    System.out.println("Notifikasi : "+e);
                    chipEncounter.tampil(KUNING,"Belum dikirim","SATUSEHAT tidak terhubung",
                            "Dokter tidak bisa dicek, SATUSEHAT tidak terhubung. Saat Cetak Barcode RM petugas diminta konfirmasi untuk lanjut.",false,false);
                }
            }
        }.execute();
    }

    private void kunci(String alasan){
        for(AbstractButton t:tombol){
            if(!semula.containsKey(t)){
                semula.put(t,t.isEnabled());
            }
            t.setEnabled(false);
            t.setToolTipText(alasan);
        }
    }

    private void buka(){
        for(AbstractButton t:tombol){
            if(semula.containsKey(t)){
                t.setEnabled(semula.remove(t));
                t.setToolTipText(null);
            }
        }
    }

    /**
     * Chip/pil status : latar warna status yang dipudarkan, titik status, teks tebal, rincian tipis, dan
     * tanda panah bila bisa diklik untuk diperbaiki. Titik berdenyut selama proses berjalan.
     */
    /** Dipakai juga modif.IndikatorBayiGabung (Ranap Gabung). */
    static class Chip extends JLabel {
        private Color warna=ABU;
        private String rincian="";
        private boolean panah=false,disorot=false;
        private float denyut=1f;
        private final Timer animasi;

        Chip(){
            setOpaque(false);
            setFont(new Font("Tahoma",Font.BOLD,11));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setVisible(false);
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) { disorot=true; repaint(); }
                @Override
                public void mouseExited(MouseEvent e) { disorot=false; repaint(); }
            });
            animasi=new Timer(60,new ActionListener() {
                private float langkah=-0.06f;
                @Override
                public void actionPerformed(ActionEvent e) {
                    denyut=denyut+langkah;
                    if((denyut<=0.3f)||(denyut>=1f)){
                        langkah=-langkah;
                        denyut=Math.max(0.3f,Math.min(1f,denyut));
                    }
                    repaint();
                }
            });
        }

        void tampil(Color warna,String teks,String rincian,String keterangan,boolean panah,boolean berdenyut){
            this.warna=warna;
            this.rincian=rincian;
            this.panah=panah;
            //hijau (IHS Siap / Encounter OK) sudah final dan tidak membuka form : kursor biasa, bukan tangan
            setCursor(Cursor.getPredefinedCursor((panah||!warna.equals(HIJAU))?Cursor.HAND_CURSOR:Cursor.DEFAULT_CURSOR));
            if(berdenyut){
                animasi.start();
            }else{
                animasi.stop();
                denyut=1f;
            }
            setText(teks);
            setToolTipText(keterangan);
            setVisible(true);
            repaint();
        }

        @Override
        public void setVisible(boolean tampak) {
            super.setVisible(tampak);
            if(!tampak&&(animasi!=null)){
                animasi.stop();
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2=(Graphics2D)g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            String teks=getText();
            int tinggi=Math.min(getHeight()-2,19),atas=(getHeight()-tinggi)/2,titik=7,kiri=8,jarak=6;
            int ruangPanah=panah?14:0,maks=getWidth()-1;
            Font tebal=getFont(),tipis=tebal.deriveFont(Font.PLAIN);
            FontMetrics fmTebal=g2.getFontMetrics(tebal),fmTipis=g2.getFontMetrics(tipis);
            //rincian dipotong dengan "..." bila tidak muat
            int dasar=kiri+titik+jarak+fmTebal.stringWidth(teks)+ruangPanah+10;
            String sisa=rincian;
            if(!sisa.equals("")){
                int muat=maks-dasar-8;
                if(fmTipis.stringWidth(sisa)>muat){
                    while((sisa.length()>0)&&(fmTipis.stringWidth(sisa+"...")>muat)){
                        sisa=sisa.substring(0,sisa.length()-1);
                    }
                    sisa=sisa.trim().equals("")?"":sisa.trim()+"...";
                }
            }
            int lebar=Math.min(dasar+(sisa.equals("")?0:8+fmTipis.stringWidth(sisa)),maks);
            //latar dan garis tepi
            g2.setColor(campur(warna,disorot?0.78f:0.88f));
            g2.fillRoundRect(0,atas,lebar,tinggi,tinggi,tinggi);
            g2.setColor(campur(warna,disorot?0.35f:0.55f));
            g2.drawRoundRect(0,atas,lebar,tinggi,tinggi,tinggi);
            //titik status dengan lingkar halus
            int ty=atas+(tinggi-titik)/2;
            g2.setColor(new Color(warna.getRed(),warna.getGreen(),warna.getBlue(),(int)(70*denyut)));
            g2.fillOval(kiri-2,ty-2,titik+4,titik+4);
            g2.setColor(new Color(warna.getRed(),warna.getGreen(),warna.getBlue(),(int)(255*denyut)));
            g2.fillOval(kiri,ty,titik,titik);
            //teks tebal lalu rincian tipis
            Color tulisan=gelap(warna);
            int baseline=atas+(tinggi-fmTebal.getHeight())/2+fmTebal.getAscent(),tx=kiri+titik+jarak;
            g2.setFont(tebal);
            g2.setColor(tulisan);
            g2.drawString(teks,tx,baseline);
            if(!sisa.equals("")){
                tx=tx+fmTebal.stringWidth(teks)+8;
                g2.setColor(campur(tulisan,0.25f));
                g2.fillOval(tx-5,atas+tinggi/2-1,2,2);
                g2.setFont(tipis);
                g2.drawString(sisa,tx,baseline);
            }
            //panah tanda bisa diklik untuk diperbaiki
            if(panah){
                int px=lebar-13,py=atas+tinggi/2;
                g2.setColor(tulisan);
                g2.setStroke(new BasicStroke(1.6f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
                g2.drawLine(px,py-3,px+3,py);
                g2.drawLine(px+3,py,px,py+3);
            }
            g2.dispose();
        }

        /** Warna dicampur putih, porsi 0 = warna asli, 1 = putih. */
        private static Color campur(Color w,float porsi){
            return new Color((int)(w.getRed()+(255-w.getRed())*porsi),
                    (int)(w.getGreen()+(255-w.getGreen())*porsi),
                    (int)(w.getBlue()+(255-w.getBlue())*porsi));
        }

        private static Color gelap(Color w){
            return new Color((int)(w.getRed()*0.62f),(int)(w.getGreen()*0.62f),(int)(w.getBlue()*0.62f));
        }
    }
}
