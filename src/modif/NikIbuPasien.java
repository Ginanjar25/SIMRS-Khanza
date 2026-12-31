package modif;

import fungsi.akses;
import fungsi.koneksiDB;
import java.awt.Color;
import java.awt.Container;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import javax.swing.JOptionPane;
import javax.swing.SwingWorker;
import javax.swing.text.JTextComponent;

/**
 * Field "NIK Ibu" di form Data Pasien (DlgPasien), untuk bayi yang belum punya IHS dengan NIK sendiri.
 * Disimpan di pasien_satusehat_ihs.nik_ibu (tabel IHS RSPW), bukan di tabel pasien Khanza, lalu dipakai
 * tab Bayi di Perbaikan IHS untuk mendaftarkan IHS bayi ke SATUSEHAT dengan NIK ibu.
 * Hanya untuk bayi berumur kurang dari BATAS_HARI hari (aturan SATUSEHAT untuk identitas NIK ibu).
 * Begitu No.KTP bayi berisi 16 digit, NIK itu dicek ke SATUSEHAT di latar : bila IHS-nya ada, NIK ibu tidak
 * diperlukan (isian hilang); bila tidak ada, atau bayi belum punya NIK, NIK ibu wajib diisi.
 * Bila ibu tercatat di Pendaftaran Bayi atau Ranap Gabung, NIK ibu terisi otomatis.
 */
public class NikIbuPasien {
    /** Umur bayi (hari) yang masih boleh memakai NIK ibu. */
    public static final int BATAS_HARI=60;
    //hasil cek IHS NIK pasien
    private static final int NIK_PUNYA_IHS=0,NIK_DICEK=1,NIK_TANPA_IHS=2,NIK_TIDAK_DICEK=3;
    //hasil cek per NIK selama aplikasi terbuka (hanya diakses di EDT), tidak ditulis ke tabel IHS
    private static final Map<String,Integer> HASIL_CEK=new HashMap<>();
    //warna sama dengan lampu SATUSEHAT (IndikatorIHS)
    private static final Color ABU=new Color(140,140,140),MERAH=new Color(217,48,37),BIRU=new Color(37,99,235);
    private final Connection koneksi=koneksiDB.condb();
    private final IhsPasienCache cacheIhs=new IhsPasienCache();
    private final widget.Label label=new widget.Label();
    private final widget.TextBox isian=new widget.TextBox();
    //status di sebelah isian, chip yang sama dengan lampu SATUSEHAT di Registrasi/IGD
    private final IndikatorIHS.Chip keterangan=new IndikatorIHS.Chip();
    private widget.Tanggal tglLahir;
    private JTextComponent nikPasien;
    //pasien yang sedang tampil, kosong untuk pasien baru
    private String noRmTampil="";
    //NIK ibu yang tersimpan di tabel IHS untuk pasien yang sedang tampil
    private String tersimpan="";
    //isian tampil dan dipakai; wajib = harus diisi saat simpan
    private boolean aktif=false,wajib=false,sedangDicek=false;
    //isian diisi otomatis dari data ibu dan belum diubah petugas
    private boolean dariDataIbu=false,mengisiSendiri=false;

    /**
     * Memasang label dan isian di panel form pada posisi x,y.
     * @param tglLahir isian Tgl. Lahir form, menentukan isian tampil atau tidak.
     * @param nikPasien isian No.KTP pasien : bila NIK ini sudah punya IHS, NIK ibu tidak diperlukan.
     */
    public void pasang(Container form,int x,int y,widget.Tanggal tglLahir,JTextComponent nikPasien){
        this.tglLahir=tglLahir;
        this.nikPasien=nikPasien;
        label.setText("NIK Ibu :");
        label.setName("LabelNikIbu");
        form.add(label);
        label.setBounds(x,y,95,23);
        isian.setName("TNikIbu");
        isian.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override
            public void keyTyped(java.awt.event.KeyEvent e) {
                if(!Character.isDigit(e.getKeyChar())||(isian.getText().length()>=16&&isian.getSelectedText()==null)){
                    e.consume();
                }
            }
        });
        isian.getDocument().addDocumentListener(new Ubah(()->{
            if(!mengisiSendiri&&dariDataIbu){
                dariDataIbu=false;
                aturAktif();
            }
        }));
        form.add(isian);
        isian.setBounds(x+98,y,125,23);
        keterangan.setName("ChipNikIbu");
        keterangan.setCursor(java.awt.Cursor.getDefaultCursor());
        form.add(keterangan);
        //berakhir sebelum kolom kanan form (label Instansi Pasien di x=390)
        keterangan.setBounds(x+228,y,156,23);
        tglLahir.addItemListener(e->aturAktif());
        //form Khanza mengganti document No.KTP (batasInput) setelah isian ini dipasang : pendengar ikut dipindah
        final Ubah dengarNik=new Ubah(this::aturAktif);
        nikPasien.getDocument().addDocumentListener(dengarNik);
        nikPasien.addPropertyChangeListener("document",e->{
            if(e.getOldValue() instanceof javax.swing.text.Document){
                ((javax.swing.text.Document)e.getOldValue()).removeDocumentListener(dengarNik);
            }
            if(e.getNewValue() instanceof javax.swing.text.Document){
                ((javax.swing.text.Document)e.getNewValue()).addDocumentListener(dengarNik);
            }
            aturAktif();
        });
        aturAktif();
    }

    /** Mengisi field untuk pasien yang dipilih : dari tabel IHS, atau dari data ibu bila belum pernah disimpan. */
    public void tampil(String noRm){
        noRm=noRm.trim();
        noRmTampil=noRm;
        lupakanGangguan();
        IhsPasienCache.Baris b=cacheIhs.baca(noRm);
        tersimpan=(b==null)?"":b.nikIbu;
        isiSendiri(tersimpan);
        dariDataIbu=false;
        aturAktif();
        if(tersimpan.equals("")&&aktif){
            String tercatat=nikIbuTercatat(koneksi,noRm);
            if(!tercatat.equals("")){
                isiSendiri(tercatat);
                dariDataIbu=true;
                aturAktif();
            }
        }
    }

    public void kosongkan(){
        noRmTampil="";
        tersimpan="";
        dariDataIbu=false;
        lupakanGangguan();
        isiSendiri("");
        aturAktif();
    }

    /** SATUSEHAT yang tadi tidak terhubung dicoba lagi saat pasien lain dipilih atau form dikosongkan. */
    private static void lupakanGangguan(){
        HASIL_CEK.values().removeIf(h->h==NIK_TIDAK_DICEK);
    }

    private void isiSendiri(String teks){
        mengisiSendiri=true;
        isian.setText(teks);
        mengisiSendiri=false;
    }

    /**
     * Isian tampil untuk bayi < BATAS_HARI hari yang belum punya IHS dengan NIK sendiri, dan wajib diisi bila NIK bayi
     * tidak ada atau tidak ditemukan di SATUSEHAT. Di luar itu disembunyikan dan isinya kembali ke NIK ibu yang tersimpan.
     */
    private void aturAktif(){
        int status=(umurHari()<BATAS_HARI)?statusNikPasien():NIK_PUNYA_IHS;
        aktif=(umurHari()<BATAS_HARI)&&(status!=NIK_PUNYA_IHS);
        wajib=aktif&&(status==NIK_TANPA_IHS);
        sedangDicek=aktif&&(status==NIK_DICEK);
        label.setVisible(aktif);
        isian.setVisible(aktif);
        keterangan.setVisible(false);
        if(!aktif){
            isiSendiri(tersimpan);
            dariDataIbu=false;
            return;
        }
        isian.setToolTipText("NIK ibu kandung (16 digit), untuk bayi < "+BATAS_HARI+" hari yang belum punya IHS dengan NIK sendiri. Dipakai mendaftarkan IHS bayi ke SATUSEHAT.");
        boolean punyaNik=nikPasien.getText().trim().matches("\\d{16}");
        if(sedangDicek){
            chip(ABU,"Mencari IHS...","No.KTP bayi sedang dicek ke SATUSEHAT. Bila IHS-nya ada, NIK ibu tidak diperlukan.",true);
        }else if(dariDataIbu){
            chip(BIRU,"Data ibu, klik Ganti","Diambil dari Pendaftaran Bayi / Ranap Gabung. Tersimpan setelah data pasien disimpan (Ganti).",false);
        }else if(wajib){
            chip(MERAH,"Wajib diisi",punyaNik
                    ?"NIK bayi belum terdaftar di SATUSEHAT, IHS bayi didaftarkan dengan NIK ibu kandung."
                    :"Bayi belum punya NIK sendiri, IHS bayi didaftarkan dengan NIK ibu kandung.",false);
        }else{
            chip(ABU,"IHS tak bisa dicek","SATUSEHAT tidak terhubung atau tidak aktif, NIK ibu boleh dikosongkan.",false);
        }
    }

    /** Chip status (tanpa panah, tidak bisa diklik); alasan lengkap ada di tooltip. */
    private void chip(Color warna,String teks,String keteranganLengkap,boolean berdenyut){
        keterangan.tampil(warna,teks,"",keteranganLengkap,false,berdenyut);
        keterangan.setCursor(java.awt.Cursor.getDefaultCursor());
    }

    /**
     * Status IHS untuk NIK di isian No.KTP : dari tabel IHS (pasien yang tampil), dari hasil cek sebelumnya, atau
     * memulai cek ke SATUSEHAT di latar.
     */
    private int statusNikPasien(){
        final String nik=nikPasien.getText().trim();
        if(!nik.matches("\\d{16}")){
            return NIK_TANPA_IHS;
        }
        if(!noRmTampil.equals("")){
            IhsPasienCache.Baris b=cacheIhs.baca(noRmTampil);
            if((b!=null)&&b.status.equals(IhsPasienCache.VERIFIED)&&!b.ihs.equals("")&&b.nik.equals(nik)){
                return NIK_PUNYA_IHS;
            }
        }
        Integer hasil=HASIL_CEK.get(nik);
        if(hasil!=null){
            return hasil;
        }
        if(!EncounterTPP.aktif()){
            return NIK_TIDAK_DICEK;
        }
        HASIL_CEK.put(nik,NIK_DICEK);
        new SwingWorker<String,Void>() {
            @Override
            protected String doInBackground() throws Exception {
                return EncounterTPP.satuSehat().cariIhsPasien(nik);
            }
            @Override
            protected void done() {
                try{
                    String ihs=get();
                    HASIL_CEK.put(nik,ihs.equals("")?NIK_TANPA_IHS:NIK_PUNYA_IHS);
                    System.out.println("NikIbuPasien: NIK bayi "+nik+(ihs.equals("")?" belum terdaftar di SATUSEHAT":" sudah ber-IHS "+ihs));
                }catch(Exception e){
                    HASIL_CEK.put(nik,NIK_TIDAK_DICEK);
                    System.out.println("Notifikasi : "+e);
                }
                aturAktif();
            }
        }.execute();
        return NIK_DICEK;
    }

    /** @return umur dalam hari dari isian Tgl. Lahir, besar sekali bila tidak terbaca. */
    private long umurHari(){
        try{
            Date lahir=tglLahir.getDate();
            LocalDate tgl=lahir.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
            return ChronoUnit.DAYS.between(tgl,LocalDate.now());
        }catch(Exception e){
            return Long.MAX_VALUE;
        }
    }

    /**
     * Cek sebelum simpan/ganti data pasien. Menampilkan pesan dan mengembalikan false bila NIK bayi masih dicek,
     * NIK ibu wajib tetapi kosong, isian tidak sah, atau IHS bayi sudah terdaftar dengan NIK ibu lain.
     */
    public boolean valid(String noRm,String nikPasien){
        String nik=isian.getText().trim();
        IhsPasienCache.Baris b=cacheIhs.baca(noRm.trim());
        if((b!=null)&&b.status.equals(IhsPasienCache.BAYI_NIK_IBU)&&!b.ihs.equals("")&&!b.nikIbu.equals(nik)){
            isiSendiri(b.nikIbu);
            JOptionPane.showMessageDialog(null,"IHS bayi ini sudah terdaftar di SATUSEHAT dengan NIK ibu "+b.nikIbu+".\n"
                    +"NIK ibu tidak bisa diubah dari sini. Perbaiki lewat Perbaikan IHS (tab Bayi).","NIK Ibu",JOptionPane.WARNING_MESSAGE);
            return false;
        }
        //isian tersembunyi : tidak ada yang diubah petugas
        if(!aktif){
            return true;
        }
        if(sedangDicek){
            JOptionPane.showMessageDialog(null,"NIK bayi masih dicek ke SATUSEHAT.\nTunggu sebentar sampai keterangan di sebelah NIK Ibu berubah, lalu klik lagi.",
                    "NIK Ibu",JOptionPane.INFORMATION_MESSAGE);
            return false;
        }
        if(nik.equals("")){
            if(wajib){
                pesan("NIK ibu wajib diisi untuk bayi < "+BATAS_HARI+" hari yang "
                        +(nikPasien.trim().matches("\\d{16}")?"NIK-nya belum terdaftar di SATUSEHAT":"belum punya NIK sendiri")
                        +".\nIHS bayi didaftarkan ke SATUSEHAT dengan NIK ibu kandung (lihat KTP/KK ibu).");
                return false;
            }
            return true;
        }
        if(!nik.matches("\\d{16}")){
            pesan("NIK ibu harus 16 digit angka.");
            return false;
        }
        if(nik.equals(nikPasien.trim())){
            pesan("NIK ibu sama dengan NIK pasien. Isi dengan NIK ibu kandung.");
            return false;
        }
        if(EncounterSatuSehat.tglLahirIbu(nik).equals("")){
            pesan("NIK "+nik+" bukan NIK perempuan (tanggal lahir di NIK tidak wajar).\n"
                    +"SATUSEHAT mendaftarkan bayi dengan NIK ibu, bukan NIK ayah. Cocokkan dengan KTP/KK ibu.");
            return false;
        }
        return true;
    }

    /** Menyimpan isian ke pasien_satusehat_ihs.nik_ibu setelah data pasien tersimpan. Kosong menghapus NIK ibu. */
    public void simpan(String noRm,String nikPasien){
        if(!aktif){
            return;
        }
        noRm=noRm.trim();
        String nik=isian.getText().trim();
        IhsPasienCache.Baris b=cacheIhs.baca(noRm);
        if(nik.equals("")&&((b==null)||b.nikIbu.equals(""))){
            return;
        }
        if((b!=null)&&b.nikIbu.equals(nik)){
            return;
        }
        //baris baru tanpa IHS : status hanya penanda awal, lampu IHS mengecek ulang karena ihs_number masih kosong
        try(PreparedStatement ps=koneksi.prepareStatement(
                "insert into pasien_satusehat_ihs(no_rkm_medis,ihs_number,nik,nik_ibu,status_verifikasi,sumber,user_update) values(?,null,null,?,?,'CARI_NIK',?) "
                +"on duplicate key update nik_ibu=values(nik_ibu),user_update=values(user_update)")){
            ps.setString(1,noRm);
            ps.setString(2,nik.equals("")?null:nik);
            ps.setString(3,nikPasien.trim().matches("\\d{16}")?IhsPasienCache.NO_PAT_IHS:IhsPasienCache.INVALID_NIK);
            ps.setString(4,akses.getkode());
            ps.executeUpdate();
            System.out.println("NikIbuPasien: NIK ibu pasien "+noRm+" "+(nik.equals("")?"dihapus":"disimpan "+nik)+" oleh "+akses.getkode());
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
            JOptionPane.showMessageDialog(null,"Data pasien tersimpan, tetapi NIK ibu gagal disimpan ke data IHS.\n"+e.getMessage());
        }
    }

    /**
     * NIK ibu dari data yang pasti menghubungkan bayi dengan ibunya : Pendaftaran Bayi (no_rkm_medis_ibu),
     * lalu Ranap Gabung (registrasi ibu). Kosong bila tidak ada, atau NIK ibu bukan NIK perempuan 16 digit.
     */
    public static String nikIbuTercatat(Connection koneksi,String noRm){
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select ibu.no_ktp from pendaftaran_bayi inner join pasien ibu on ibu.no_rkm_medis=pendaftaran_bayi.no_rkm_medis_ibu "
                +"where pendaftaran_bayi.no_rkm_medis=? "
                +"union all "
                +"select ibu.no_ktp from reg_periksa bayi inner join ranap_gabung on ranap_gabung.no_rawat2=bayi.no_rawat "
                +"inner join reg_periksa regibu on regibu.no_rawat=ranap_gabung.no_rawat inner join pasien ibu on ibu.no_rkm_medis=regibu.no_rkm_medis "
                +"where bayi.no_rkm_medis=?")){
            ps.setString(1,noRm);
            ps.setString(2,noRm);
            try(ResultSet rs=ps.executeQuery()){
                while(rs.next()){
                    String nik=rs.getString(1)==null?"":rs.getString(1).trim();
                    if(!EncounterSatuSehat.tglLahirIbu(nik).equals("")){
                        return nik;
                    }
                }
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
        }
        return "";
    }

    private void pesan(String isi){
        JOptionPane.showMessageDialog(null,isi,"NIK Ibu",JOptionPane.WARNING_MESSAGE);
        isian.requestFocus();
    }

    /** DocumentListener yang menjalankan satu aksi untuk semua perubahan teks. */
    private static class Ubah implements javax.swing.event.DocumentListener {
        private final Runnable aksi;
        Ubah(Runnable aksi){
            this.aksi=aksi;
        }
        @Override public void insertUpdate(javax.swing.event.DocumentEvent e){ aksi.run(); }
        @Override public void removeUpdate(javax.swing.event.DocumentEvent e){ aksi.run(); }
        @Override public void changedUpdate(javax.swing.event.DocumentEvent e){ aksi.run(); }
    }
}
