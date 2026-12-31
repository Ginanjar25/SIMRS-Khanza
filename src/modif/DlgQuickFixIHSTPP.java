package modif;

import fungsi.koneksiDB;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.KeyStroke;
import javax.swing.SwingWorker;
import javax.swing.WindowConstants;

/**
 * Perbaikan cepat data IHS pasien dari form registrasi.
 * Tab 1 : koreksi NIK pasien dengan NIK dari data Mobile JKN (referensi_mobilejkn_bpjs) atau ketikan petugas,
 * dicek ke SATUSEHAT sebelum disimpan.
 * Tab 3 : bayi < 1 tahun tanpa NIK didaftarkan ke SATUSEHAT memakai NIK ibu. NIK ibu dan IHS bayi disimpan
 * di pasien_satusehat_ihs, pasien.no_ktp tidak diubah.
 * Tab 2 : pasien ber-NIK 16 digit yang belum ada di SATUSEHAT didaftarkan (POST /Patient) dengan data dari Data Pasien.
 */
public class DlgQuickFixIHSTPP extends JDialog {
    private final Connection koneksi=koneksiDB.condb();
    private final KwitansiUI UI=new KwitansiUI();
    private final IhsPasienCache cacheIhs=new IhsPasienCache();
    private final String noRm;
    private final widget.ComboBox CmbMjkn=new widget.ComboBox();
    private final widget.TextBox TNikBaru=new widget.TextBox();
    private final widget.Label LInfo=new widget.Label(),LInfoBayi=new widget.Label();
    private final widget.ComboBox CmbIbu=new widget.ComboBox();
    private final widget.TextBox TNikIbu=new widget.TextBox(),TKelahiranKe=new widget.TextBox(),TRmIbu=new widget.TextBox(),TNmIbuRm=new widget.TextBox();
    private final widget.TabPane tab=new widget.TabPane();
    private widget.PanelBiasa FormBayi,FormBaru;
    private final widget.Label LInfoBaru=new widget.Label();
    private widget.Label LRmIbu,LCatatanBayi;
    private widget.Button BtnCariIbu;
    private static final String IBU_LAIN="Ibu lain, cari No.RM...";
    private widget.Button BtnSimpan,BtnOtorisasi;
    private String nikLama="",nama="",tglLahir="",jk="",alamat="",namaIbu="",nikIbuLama="",
                   nmPropinsi="",nmKabupaten="",nmKecamatan="",nmKelurahan="";
    private boolean bayi=false;
    private boolean tersimpan=false;

    private DlgQuickFixIHSTPP(Window induk,String noRm){
        super(induk,"Perbaikan IHS Pasien",ModalityType.APPLICATION_MODAL);
        this.noRm=noRm;
        bacaPasien();
        initComponents();
        isiPilihanMjkn();
        isiPilihanIbu();
        //NIK salah : tab 1. NIK benar tetapi belum ada di SATUSEHAT : tab 2. Bayi tanpa NIK : tab 3
        if(bayi&&!nikLama.matches("\\d{16}")){
            tab.setSelectedComponent(FormBayi);
        }else if(nikLama.matches("\\d{16}")){
            tab.setSelectedComponent(FormBaru);
        }
        pack();
        setLocationRelativeTo(induk);
    }

    /**
     * Membuka dialog dan menunggu sampai ditutup.
     * @return true bila NIK pasien berhasil diubah.
     */
    public static boolean buka(Component dari,String noRm){
        Window induk=(dari==null)?null:javax.swing.SwingUtilities.getWindowAncestor(dari);
        DlgQuickFixIHSTPP dlg=new DlgQuickFixIHSTPP(induk,noRm);
        dlg.setVisible(true);
        if(dlg.tersimpan){
            //kunjungan beberapa hari terakhir yang tertahan karena IHS ikut dikirim
            new EncounterTPP().kirimTertunda(noRm);
        }
        return dlg.tersimpan;
    }

    private void bacaPasien(){
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select pasien.nm_pasien,ifnull(pasien.no_ktp,'') as nik,ifnull(pasien.tgl_lahir,'') as tgl_lahir,pasien.jk,ifnull(pasien.alamat,'') as alamat,"
                +"ifnull(pasien.nm_ibu,'') as nm_ibu,ifnull(timestampdiff(year,pasien.tgl_lahir,curdate()),1) as umur,"
                +"ifnull(propinsi.nm_prop,'') as nm_prop,ifnull(kabupaten.nm_kab,'') as nm_kab,ifnull(kecamatan.nm_kec,'') as nm_kec,ifnull(kelurahan.nm_kel,'') as nm_kel "
                +"from pasien left join propinsi on propinsi.kd_prop=pasien.kd_prop left join kabupaten on kabupaten.kd_kab=pasien.kd_kab "
                +"left join kecamatan on kecamatan.kd_kec=pasien.kd_kec left join kelurahan on kelurahan.kd_kel=pasien.kd_kel where pasien.no_rkm_medis=?")){
            ps.setString(1,noRm);
            try(ResultSet rs=ps.executeQuery()){
                if(rs.next()){
                    nama=rs.getString("nm_pasien");
                    nikLama=rs.getString("nik").trim();
                    tglLahir=rs.getString("tgl_lahir");
                    jk=rs.getString("jk");
                    alamat=rs.getString("alamat");
                    namaIbu=rs.getString("nm_ibu").trim();
                    nmPropinsi=rs.getString("nm_prop");
                    nmKabupaten=rs.getString("nm_kab");
                    nmKecamatan=rs.getString("nm_kec");
                    nmKelurahan=rs.getString("nm_kel");
                    bayi=rs.getInt("umur")<1;
                }
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
        }
        IhsPasienCache.Baris tersimpan=cacheIhs.baca(noRm);
        if(tersimpan!=null){
            nikIbuLama=tersimpan.nikIbu;
        }
    }

    private void initComponents(){
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setUndecorated(true);
        setResizable(false);

        widget.InternalFrame internalFrame1=new widget.InternalFrame();
        internalFrame1.setBorder(UI.judul("::[ Perbaikan IHS Pasien ]::"));
        internalFrame1.setLayout(new BorderLayout(1,1));

        widget.PanelBiasa FormInput=new widget.PanelBiasa();
        FormInput.setLayout(null);
        FormInput.setPreferredSize(new Dimension(560,165));
        FormInput.add(UI.label("Pasien :",0,10,85));
        FormInput.add(UI.info(noRm,88,10,90));
        FormInput.add(UI.info(nama,180,10,360));
        FormInput.add(UI.label("NIK Sekarang :",0,40,85));
        FormInput.add(UI.info(nikLama.equals("")?"-":nikLama,88,40,200));
        FormInput.add(UI.label("Data MJKN :",0,70,85));
        CmbMjkn.setBounds(88,70,200,23);
        CmbMjkn.addActionListener(evt->{
            Object pilih=CmbMjkn.getSelectedItem();
            if((pilih!=null)&&pilih.toString().matches("\\d{16}.*")){
                TNikBaru.setText(pilih.toString().substring(0,16));
            }
        });
        FormInput.add(CmbMjkn);
        FormInput.add(UI.label("NIK Baru :",0,100,85));
        TNikBaru.setBounds(88,100,200,23);
        TNikBaru.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override
            public void keyPressed(java.awt.event.KeyEvent evt) {
                if(evt.getKeyCode()==java.awt.event.KeyEvent.VK_ENTER){
                    BtnSimpanActionPerformed();
                }
            }
        });
        FormInput.add(TNikBaru);
        LInfo.setBounds(295,100,250,23);
        LInfo.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        FormInput.add(LInfo);

        tab.setFont(new java.awt.Font("Tahoma",0,11));
        tab.addTab("1. Koreksi NIK",FormInput);
        tab.addTab("2. Pasien Baru",panelBaru());
        tab.addTab("3. Bayi < 1 Th",panelBayi());
        boolean nikValid=nikLama.matches("\\d{16}");
        tab.setEnabledAt(1,nikValid);
        tab.setToolTipTextAt(1,nikValid?"Daftarkan pasien ber-NIK yang belum ada di SATUSEHAT":"Hanya untuk pasien dengan NIK 16 digit, perbaiki NIK di tab 1");
        tab.setEnabledAt(2,bayi);
        tab.setToolTipTextAt(2,bayi?"Daftarkan bayi ke SATUSEHAT memakai NIK ibu":"Hanya untuk pasien berumur di bawah 1 tahun");
        tab.addChangeListener(evt->BtnSimpan.setToolTipText(tab.getSelectedComponent()==FormBayi
                ?"Alt+S, daftarkan bayi ke SATUSEHAT dengan NIK ibu lalu simpan"
                :(tab.getSelectedComponent()==FormBaru?"Alt+S, daftarkan pasien ke SATUSEHAT":"Alt+S, cek NIK ke SATUSEHAT lalu simpan")));

        widget.panelisi panelGlass8=new widget.panelisi();
        panelGlass8.setPreferredSize(new Dimension(100,56));
        panelGlass8.setLayout(new FlowLayout(FlowLayout.LEFT,5,9));
        BtnSimpan=UI.tombol("Simpan","save-16x16.png",'S',100);
        BtnSimpan.setToolTipText("Alt+S, cek NIK ke SATUSEHAT lalu simpan");
        BtnSimpan.addActionListener(evt->{
            if(tab.getSelectedComponent()==FormBayi){
                simpanBayi();
            }else if(tab.getSelectedComponent()==FormBaru){
                simpanPasienBaru();
            }else{
                BtnSimpanActionPerformed();
            }
        });
        BtnOtorisasi=UI.tombol("Request Otorisasi","accept.png",'R',150);
        BtnOtorisasi.setToolTipText("Alt+R, minta supervisor/IT mengizinkan pasien ini dilanjutkan walau IHS belum terbit");
        BtnOtorisasi.addActionListener(evt->{
            String pesan="Pasien "+noRm+" "+nama+": IHS belum terbit. NIK "+(nikLama.equals("")?"kosong":nikLama)
                    +". Pencarian IHS dan percobaan input IHS tidak berhasil.";
            //permintaan terkirim : dialog ditutup, petugas menunggu persetujuan lalu klik Simpan registrasi lagi
            if(new EncounterTPP().mintaOtorisasiIhs(this,noRm,pesan)){
                dispose();
            }
        });
        widget.Button BtnKeluar=UI.tombol("Tutup","cross.png",'T',100);
        BtnKeluar.addActionListener(evt->dispose());
        panelGlass8.add(BtnSimpan);
        panelGlass8.add(BtnOtorisasi);
        panelGlass8.add(BtnKeluar);

        internalFrame1.add(tab,BorderLayout.CENTER);
        internalFrame1.add(panelGlass8,BorderLayout.PAGE_END);
        setContentPane(internalFrame1);
        getRootPane().registerKeyboardAction(evt->dispose(),KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE,0),JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    private widget.PanelBiasa panelBaru(){
        FormBaru=new widget.PanelBiasa();
        FormBaru.setLayout(null);
        FormBaru.setPreferredSize(new Dimension(560,220));
        FormBaru.add(UI.label("Pasien :",0,10,85));
        FormBaru.add(UI.info(noRm,88,10,90));
        FormBaru.add(UI.info(nama,180,10,360));
        FormBaru.add(UI.label("NIK :",0,40,85));
        FormBaru.add(UI.info(nikLama.equals("")?"-":nikLama,88,40,140));
        FormBaru.add(UI.label("Tgl.Lahir :",230,40,60));
        FormBaru.add(UI.info(tglIndonesia(),293,40,90));
        FormBaru.add(UI.label("J.K. :",385,40,40));
        FormBaru.add(UI.info(jk,428,40,40));
        FormBaru.add(UI.label("Wilayah :",0,70,85));
        FormBaru.add(UI.info(nmKelurahan+", "+nmKecamatan+", "+nmKabupaten+", "+nmPropinsi,88,70,452));
        FormBaru.add(UI.label("Alamat :",0,100,85));
        FormBaru.add(UI.info(alamat.equals("")?"-":alamat,88,100,452));
        LInfoBaru.setBounds(88,130,452,23);
        LInfoBaru.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        FormBaru.add(LInfoBaru);
        widget.Label catatan=UI.label("Cocokkan dengan KTP. Bila berbeda, perbaiki di Data Pasien lalu buka lagi.",88,160,450);
        catatan.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        FormBaru.add(catatan);
        return FormBaru;
    }

    private String tglIndonesia(){
        return tglLahir.length()==10?tglLahir.substring(8,10)+"-"+tglLahir.substring(5,7)+"-"+tglLahir.substring(0,4):tglLahir;
    }

    private widget.PanelBiasa panelBayi(){
        FormBayi=new widget.PanelBiasa();
        FormBayi.setLayout(null);
        FormBayi.setPreferredSize(new Dimension(560,220));
        FormBayi.add(UI.label("Bayi :",0,10,85));
        FormBayi.add(UI.info(noRm,88,10,90));
        FormBayi.add(UI.info(nama,180,10,360));
        FormBayi.add(UI.label("Tgl.Lahir :",0,40,85));
        FormBayi.add(UI.info(tglIndonesia(),88,40,90));
        FormBayi.add(UI.label("J.K. :",180,40,40));
        FormBayi.add(UI.info(jk,223,40,40));
        FormBayi.add(UI.label("Kelahiran Ke :",265,40,85));
        TKelahiranKe.setText("1");
        TKelahiranKe.setToolTipText("Urutan kelahiran, isi 2, 3 dst. untuk bayi kembar");
        TKelahiranKe.setBounds(353,40,40,23);
        FormBayi.add(TKelahiranKe);
        FormBayi.add(UI.label("Wilayah :",0,70,85));
        widget.TextBox TWilayah=UI.info(nmKelurahan+", "+nmKecamatan+", "+nmKabupaten+", "+nmPropinsi,88,70,452);
        TWilayah.setToolTipText("Alamat bayi dari data pasien. Kode wilayah Kemendagri dicari saat Simpan, bila tidak ditemukan bayi belum bisa didaftarkan.");
        FormBayi.add(TWilayah);
        FormBayi.add(UI.label("Nama Ibu :",0,100,85));
        FormBayi.add(UI.info(namaIbu.equals("")?"-":namaIbu,88,100,200));
        FormBayi.add(UI.label("Data Ibu :",290,100,60));
        CmbIbu.setBounds(353,100,187,23);
        CmbIbu.addActionListener(evt->pilihDataIbu());
        FormBayi.add(CmbIbu);
        FormBayi.add(UI.label("NIK Ibu :",0,130,85));
        TNikIbu.setBounds(88,130,200,23);
        TNikIbu.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override
            public void keyPressed(java.awt.event.KeyEvent evt) {
                if(evt.getKeyCode()==java.awt.event.KeyEvent.VK_ENTER){
                    simpanBayi();
                }
            }
        });
        FormBayi.add(TNikIbu);
        LInfoBayi.setBounds(295,130,250,23);
        LInfoBayi.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        FormBayi.add(LInfoBayi);
        //baris No.RM Ibu hanya tampil bila Data Ibu kosong atau petugas memilih "Ibu lain"
        LRmIbu=UI.label("No.RM Ibu :",0,160,85);
        FormBayi.add(LRmIbu);
        TRmIbu.setBounds(88,160,90,23);
        TRmIbu.setToolTipText("Ketik No.RM ibu lalu Enter, atau klik tombol di sebelahnya untuk mencari pasien");
        TRmIbu.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override
            public void keyPressed(java.awt.event.KeyEvent evt) {
                if(evt.getKeyCode()==java.awt.event.KeyEvent.VK_ENTER){
                    cariRmIbu();
                }
            }
        });
        FormBayi.add(TRmIbu);
        BtnCariIbu=UI.tombolKecil("190.png",181,160);
        BtnCariIbu.setToolTipText("Cari pasien ibu");
        BtnCariIbu.addActionListener(evt->bukaDaftarPasien());
        FormBayi.add(BtnCariIbu);
        TNmIbuRm.setEditable(false);
        TNmIbuRm.setHighlighter(null);
        TNmIbuRm.setBounds(212,160,328,23);
        FormBayi.add(TNmIbuRm);
        LCatatanBayi=UI.label("NIK ibu disimpan terpisah, NIK bayi di data pasien tidak diubah.",88,190,450);
        LCatatanBayi.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        FormBayi.add(LCatatanBayi);
        return FormBayi;
    }

    /** Data Ibu : NIK dari pasien bernama sama dengan nama ibu, ditambah pilihan mencari ibu lain lewat No.RM. */
    private void isiPilihanIbu(){
        if(!namaIbu.equals("")){
            try(PreparedStatement ps=koneksi.prepareStatement(
                    "select no_ktp,no_rkm_medis from pasien where nm_pasien=? and no_ktp regexp '^[0-9]{16}$' and no_rkm_medis<>? limit 5")){
                ps.setString(1,namaIbu);
                ps.setString(2,noRm);
                try(ResultSet rs=ps.executeQuery()){
                    while(rs.next()){
                        CmbIbu.addItem(rs.getString(1)+"  (RM "+rs.getString(2)+")");
                    }
                }
            }catch(Exception e){
                System.out.println("Notifikasi : "+e);
            }
        }
        if(CmbIbu.getItemCount()>0){
            CmbIbu.addItem(IBU_LAIN);
        }else{
            CmbIbu.addItem("-");
            CmbIbu.setEnabled(false);
            CmbIbu.setToolTipText("Tidak ada pasien bernama ibu dengan NIK 16 digit, cari lewat No.RM Ibu atau ketik NIK ibu");
            tampilBarisRm(true);
        }
        if(!nikIbuLama.equals("")){
            //NIK ibu yang pernah disimpan untuk bayi ini lebih dipercaya daripada hasil cocok nama
            TNikIbu.setText(nikIbuLama);
        }else{
            //ibu tercatat di Pendaftaran Bayi / Ranap Gabung lebih pasti daripada cocok nama
            String tercatat=NikIbuPasien.nikIbuTercatat(koneksi,noRm);
            if(!tercatat.equals("")){
                TNikIbu.setText(tercatat);
            }
        }
    }

    private void pilihDataIbu(){
        Object pilih=CmbIbu.getSelectedItem();
        if(pilih==null){
            return;
        }
        if(pilih.toString().equals(IBU_LAIN)){
            TNikIbu.setText("");
            tampilBarisRm(true);
            TRmIbu.requestFocus();
        }else if(pilih.toString().matches("\\d{16}.*")){
            TNikIbu.setText(pilih.toString().substring(0,16));
            tampilBarisRm(false);
        }
    }

    private void tampilBarisRm(boolean tampil){
        LRmIbu.setVisible(tampil);
        TRmIbu.setVisible(tampil);
        BtnCariIbu.setVisible(tampil);
        TNmIbuRm.setVisible(tampil);
        if(!tampil){
            TRmIbu.setText("");
            TNmIbuRm.setText("");
        }
        LCatatanBayi.setLocation(88,tampil?190:160);
    }

    /** Daftar pasien Khanza (DlgCariPasien) : pilih dengan klik dua kali atau Spasi. */
    private void bukaDaftarPasien(){
        final simrskhanza.DlgCariPasien cari=new simrskhanza.DlgCariPasien(null,true);
        final boolean[] dipilih={false};
        cari.getTable().addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                if(evt.getClickCount()==2){
                    dipilih[0]=true;
                    cari.dispose();
                }
            }
        });
        cari.getTable().addKeyListener(new java.awt.event.KeyAdapter() {
            @Override
            public void keyPressed(java.awt.event.KeyEvent evt) {
                if(evt.getKeyCode()==java.awt.event.KeyEvent.VK_SPACE){
                    dipilih[0]=true;
                    cari.dispose();
                }
            }
        });
        cari.emptTeks();
        cari.isCek();
        cari.setSize(Math.max(getWidth()+300,900),Math.max(getHeight()+250,500));
        cari.setLocationRelativeTo(this);
        cari.setVisible(true);
        int baris=cari.getTable().getSelectedRow();
        if(dipilih[0]&&(baris!=-1)){
            TRmIbu.setText(cari.getTable().getValueAt(baris,0).toString());
            cariRmIbu();
        }
    }

    /** Mengambil NIK dari pasien ibu berdasarkan No.RM yang diketik atau dipilih petugas. */
    private void cariRmIbu(){
        String rm=TRmIbu.getText().trim();
        TNmIbuRm.setText("");
        if(rm.equals("")){
            TRmIbu.requestFocus();
            return;
        }
        if(rm.equals(noRm)){
            TNmIbuRm.setText("No.RM ini milik bayi sendiri");
            return;
        }
        try(PreparedStatement ps=koneksi.prepareStatement("select nm_pasien,jk,ifnull(no_ktp,'') from pasien where no_rkm_medis=?")){
            ps.setString(1,rm);
            try(ResultSet rs=ps.executeQuery()){
                if(!rs.next()){
                    TNmIbuRm.setText("No.RM tidak ditemukan");
                    return;
                }
                String nik=rs.getString(3).trim();
                if(!nik.matches("\\d{16}")){
                    TNmIbuRm.setText(rs.getString(1)+" - NIK belum 16 digit, perbaiki data ibu");
                    return;
                }
                TNmIbuRm.setText(rs.getString(1)+(rs.getString(2).equals("P")?"":" (J.K. bukan P)"));
                TNikIbu.setText(nik);
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
        }
    }

    private void isiPilihanMjkn(){
        CmbMjkn.addItem("-");
        for(String[] n:nikDariMjkn()){
            CmbMjkn.addItem(n[0]+"  ("+n[1]+")");
        }
        if(CmbMjkn.getItemCount()>1){
            CmbMjkn.setSelectedIndex(1);
        }else{
            CmbMjkn.setToolTipText("Tidak ada NIK 16 digit yang berbeda di data Mobile JKN pasien ini");
        }
    }

    /** NIK 16 digit dari booking Mobile JKN pasien ini (lewat no_rawat atau nomor kartu) yang beda dari NIK sekarang. */
    private java.util.List<String[]> nikDariMjkn(){
        java.util.List<String[]> hasil=new java.util.ArrayList<>();
        try(PreparedStatement ps=koneksi.prepareStatement(
                "select m.nik,max(m.tanggalperiksa) as terakhir from referensi_mobilejkn_bpjs m "
                +"left join reg_periksa r on r.no_rawat=m.no_rawat "
                +"left join pasien p on p.no_peserta=m.nomorkartu and m.nomorkartu<>'' "
                +"where (r.no_rkm_medis=? or p.no_rkm_medis=?) and m.nik regexp '^[0-9]{16}$' and m.nik<>? "
                +"group by m.nik order by terakhir desc limit 5")){
            ps.setString(1,noRm);
            ps.setString(2,noRm);
            ps.setString(3,nikLama);
            try(ResultSet rs=ps.executeQuery()){
                while(rs.next()){
                    hasil.add(new String[]{rs.getString("nik"),rs.getString("terakhir")});
                }
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
        }
        return hasil;
    }

    private void BtnSimpanActionPerformed(){
        final String nik=TNikBaru.getText().trim();
        if(!nik.matches("\\d{16}")){
            LInfo.setText("NIK harus 16 digit angka.");
            TNikBaru.requestFocus();
            return;
        }
        if(nik.equals(nikLama)){
            LInfo.setText("NIK sama dengan yang tersimpan.");
            return;
        }
        String pemilik=pemilikLain(nik);
        if(pemilik!=null){
            JOptionPane.showMessageDialog(this,"NIK "+nik+" sudah dipakai pasien lain : "+pemilik+".\nCek kemungkinan pasien ganda (gabung RM) sebelum mengubah.",
                    "NIK dipakai pasien lain",JOptionPane.WARNING_MESSAGE);
            return;
        }
        BtnSimpan.setEnabled(false);
        LInfo.setText("Mengecek ke SATUSEHAT...");
        new SwingWorker<String,Void>() {
            @Override
            protected String doInBackground() throws Exception {
                return EncounterTPP.satuSehat().cariIhsPasien(nik);
            }
            @Override
            protected void done() {
                BtnSimpan.setEnabled(true);
                LInfo.setText("");
                String ihs=null;
                try{
                    ihs=get();
                }catch(Exception e){
                    System.out.println("Notifikasi : "+e);
                    if(JOptionPane.showConfirmDialog(DlgQuickFixIHSTPP.this,"SATUSEHAT tidak terhubung, NIK belum bisa dicek.\nTetap simpan NIK "+nik+"?",
                            "Simpan tanpa cek",JOptionPane.YES_NO_OPTION,JOptionPane.QUESTION_MESSAGE)==JOptionPane.YES_OPTION){
                        simpanNik(nik,"");
                    }
                    return;
                }
                if(ihs.equals("")){
                    if(JOptionPane.showConfirmDialog(DlgQuickFixIHSTPP.this,"NIK "+nik+" tidak ditemukan di SATUSEHAT.\nTetap simpan?",
                            "NIK tidak ditemukan",JOptionPane.YES_NO_OPTION,JOptionPane.WARNING_MESSAGE)==JOptionPane.YES_OPTION){
                        simpanNik(nik,"");
                    }
                    return;
                }
                simpanNik(nik,ihs);
            }
        }.execute();
    }

    /** @return keterangan pasien lain yang sudah memakai NIK ini, null bila tidak ada. */
    private String pemilikLain(String nik){
        try(PreparedStatement ps=koneksi.prepareStatement("select no_rkm_medis,nm_pasien from pasien where no_ktp=? and no_rkm_medis<>? limit 1")){
            ps.setString(1,nik);
            ps.setString(2,noRm);
            try(ResultSet rs=ps.executeQuery()){
                if(rs.next()){
                    return rs.getString(1)+" - "+rs.getString(2);
                }
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
        }
        return null;
    }

    private void simpanNik(String nik,String ihs){
        try(PreparedStatement ps=koneksi.prepareStatement("update pasien set no_ktp=? where no_rkm_medis=?")){
            ps.setString(1,nik);
            ps.setString(2,noRm);
            if(ps.executeUpdate()!=1){
                LInfo.setText("Pasien tidak ditemukan.");
                return;
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
            LInfo.setText("Gagal menyimpan.");
            return;
        }
        System.out.println("IndikatorIHS: NIK pasien "+noRm+" diubah dari '"+nikLama+"' menjadi '"+nik+"'"+(ihs.equals("")?" (belum terkonfirmasi SATUSEHAT)":""));
        tersimpan=true;
        JOptionPane.showMessageDialog(this,"NIK pasien "+noRm+" disimpan"+(ihs.equals("")?".":"\ndan ditemukan di SATUSEHAT (IHS "+ihs+")."));
        dispose();
    }

    private void simpanBayi(){
        final EncounterSatuSehat.PasienBaru b=new EncounterSatuSehat.PasienBaru();
        b.nikIbu=TNikIbu.getText().trim();
        if(!b.nikIbu.matches("\\d{16}")){
            LInfoBayi.setText("NIK ibu harus 16 digit angka.");
            TNikIbu.requestFocus();
            return;
        }
        try{
            b.kelahiranKe=Integer.parseInt(TKelahiranKe.getText().trim());
        }catch(NumberFormatException e){
            b.kelahiranKe=0;
        }
        if(b.kelahiranKe<1||b.kelahiranKe>9){
            LInfoBayi.setText("Kelahiran ke diisi 1 - 9.");
            TKelahiranKe.requestFocus();
            return;
        }
        if(tglLahir.length()!=10){
            LInfoBayi.setText("Tgl.Lahir bayi belum diisi.");
            return;
        }
        b.nama=nama;
        b.tglLahir=tglLahir;
        b.jk=jk;
        b.alamat=alamat;
        b.namaIbu=namaIbu.equals("")?"-":namaIbu;
        final DataIbuSatuSehat rekamIbu=DataIbuSatuSehat.baca(koneksi,b.nikIbu);
        BtnSimpan.setEnabled(false);
        LInfoBayi.setText("Mendaftarkan ke SATUSEHAT...");
        new SwingWorker<String,Void>() {
            private boolean baru=false;
            private String keteranganWilayah="";
            @Override
            protected String doInBackground() throws Exception {
                EncounterSatuSehat satuSehat=EncounterTPP.satuSehat();
                //bayi yang pernah didaftarkan (mis. dari RS lain) dipakai ulang, tidak didaftarkan dua kali
                String ihs=satuSehat.cariIhsBayi(b);
                if(ihs.equals("")){
                    keteranganWilayah=isiWilayah(satuSehat,b,"Bayi");
                    if(rekamIbu!=null){
                        rekamIbu.pasangKe(satuSehat,b);
                    }
                    if(satuSehat.daftarIbuBilaBelum(b)){
                        keteranganWilayah="Ibu ikut didaftarkan ke SATUSEHAT.\n"+keteranganWilayah;
                    }
                    ihs=satuSehat.daftarPasien(b);
                    baru=true;
                }
                return ihs;
            }

            @Override
            protected void done() {
                BtnSimpan.setEnabled(true);
                LInfoBayi.setText("");
                String ihs;
                try{
                    ihs=get();
                }catch(java.util.concurrent.ExecutionException e){
                    if(e.getCause() instanceof EncounterSatuSehat.DataDitolak){
                        JOptionPane.showMessageDialog(DlgQuickFixIHSTPP.this,e.getCause().getMessage(),"Bayi belum terdaftar",JOptionPane.WARNING_MESSAGE);
                    }else{
                        System.out.println("Notifikasi : "+e.getCause());
                        JOptionPane.showMessageDialog(DlgQuickFixIHSTPP.this,"SATUSEHAT tidak terhubung, bayi belum terdaftar. Coba lagi.",
                                "Bayi belum terdaftar",JOptionPane.WARNING_MESSAGE);
                    }
                    return;
                }catch(Exception e){
                    System.out.println("Notifikasi : "+e);
                    return;
                }
                simpanIhsBayi(b.nikIbu,ihs,baru,keteranganWilayah);
            }
        }.execute();
    }

    /**
     * SATUSEHAT mewajibkan kode wilayah Kemendagri sampai kelurahan. Pasien hanya menyimpan nama wilayah :
     * nama -> kode BPS (cache/*.iyem) -> kode Kemendagri (master wilayah SATUSEHAT). Bila tidak ditemukan, pendaftaran ditahan.
     * Dipanggil di background : hanya membaca field yang sudah terisi.
     * @return keterangan alamat untuk pesan ke petugas.
     */
    private String isiWilayah(EncounterSatuSehat satuSehat,EncounterSatuSehat.PasienBaru b,String sebutan) throws Exception {
        String[] namaWilayah={nmPropinsi,nmKabupaten,nmKecamatan,nmKelurahan};
        String[] bps=WilayahIyem.kodeBps(namaWilayah[0],namaWilayah[1],namaWilayah[2],namaWilayah[3]);
        String[] kode=(bps==null)?null:satuSehat.kodeKemendagri(bps);
        if(kode==null){
            System.out.println("IndikatorIHS: alamat pasien "+noRm+" tidak bisa dipetakan : "+String.join(", ",namaWilayah)
                    +(bps==null?" (tidak ada di cache/*.iyem)":" (BPS "+bps[3]+" tidak ada di master wilayah SATUSEHAT)"));
            throw new EncounterSatuSehat.DataDitolak("Alamat "+sebutan.toLowerCase()+" tidak ditemukan di referensi wilayah :\n"
                    +namaWilayah[3]+", "+namaWilayah[2]+", "+namaWilayah[1]+", "+namaWilayah[0]+"\n\n"
                    +sebutan+" belum bisa didaftarkan ke SATUSEHAT. Hubungi supervisor atau IT.");
        }
        b.kdProvinsi=kode[0];
        b.kdKota=kode[1];
        b.kdKecamatan=kode[2];
        b.kdKelurahan=kode[3];
        return "Alamat : kelurahan "+namaWilayah[3]+" ("+kode[3]+").";
    }

    /** Tab 2 : pasien ber-NIK 16 digit yang belum ada di SATUSEHAT didaftarkan dengan data dari Data Pasien. */
    private void simpanPasienBaru(){
        final EncounterSatuSehat.PasienBaru b=new EncounterSatuSehat.PasienBaru();
        b.nik=nikLama;
        if(!b.nik.matches("\\d{16}")){
            LInfoBaru.setText("NIK pasien belum 16 digit, perbaiki di tab 1.");
            return;
        }
        if(tglLahir.length()!=10){
            LInfoBaru.setText("Tgl.Lahir pasien belum diisi di Data Pasien.");
            return;
        }
        b.nama=nama;
        b.tglLahir=tglLahir;
        b.jk=jk;
        b.alamat=alamat;
        BtnSimpan.setEnabled(false);
        LInfoBaru.setText("Mendaftarkan ke SATUSEHAT...");
        new SwingWorker<String,Void>() {
            private boolean baru=false;
            private String keteranganWilayah="";
            @Override
            protected String doInBackground() throws Exception {
                EncounterSatuSehat satuSehat=EncounterTPP.satuSehat();
                //bisa saja sudah didaftarkan RS lain sejak lampu terakhir mengecek
                String ihs=satuSehat.cariIhsPasien(b.nik);
                if(ihs.equals("")){
                    keteranganWilayah=isiWilayah(satuSehat,b,"Pasien");
                    ihs=satuSehat.daftarPasien(b);
                    baru=true;
                }
                return ihs;
            }
            @Override
            protected void done() {
                BtnSimpan.setEnabled(true);
                LInfoBaru.setText("");
                String ihs;
                try{
                    ihs=get();
                }catch(java.util.concurrent.ExecutionException e){
                    if(e.getCause() instanceof EncounterSatuSehat.DataDitolak){
                        JOptionPane.showMessageDialog(DlgQuickFixIHSTPP.this,e.getCause().getMessage(),"Pasien belum terdaftar",JOptionPane.WARNING_MESSAGE);
                    }else{
                        System.out.println("Notifikasi : "+e.getCause());
                        JOptionPane.showMessageDialog(DlgQuickFixIHSTPP.this,"SATUSEHAT tidak terhubung, pasien belum terdaftar. Coba lagi.",
                                "Pasien belum terdaftar",JOptionPane.WARNING_MESSAGE);
                    }
                    return;
                }catch(Exception e){
                    System.out.println("Notifikasi : "+e);
                    return;
                }
                cacheIhs.simpan(noRm,ihs,b.nik,"",IhsPasienCache.VERIFIED,baru?IhsPasienCache.DAFTAR_RS:IhsPasienCache.CARI_NIK);
                System.out.println("IndikatorIHS: pasien "+noRm+" NIK "+b.nik+" "+(baru?"didaftarkan":"ternyata sudah ada")+" di SATUSEHAT, IHS "+ihs+" "+keteranganWilayah);
                tersimpan=true;
                JOptionPane.showMessageDialog(DlgQuickFixIHSTPP.this,"Pasien "+(baru?"berhasil didaftarkan":"ternyata sudah terdaftar")+" di SATUSEHAT.\nIHS "+ihs
                        +(keteranganWilayah.equals("")?"":"\n"+keteranganWilayah));
                dispose();
            }
        }.execute();
    }

    private void simpanIhsBayi(String nikIbu,String ihs,boolean baru,String keteranganWilayah){
        try{
            cacheIhs.simpanBayi(noRm,ihs,nikIbu,baru);
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
            JOptionPane.showMessageDialog(this,"Bayi "+(baru?"sudah terdaftar":"ditemukan")+" di SATUSEHAT (IHS "+ihs+"), tetapi gagal disimpan.\n"
                    +"Tabel pasien_satusehat_ihs mungkin belum dibuat, hubungi IT.","Gagal menyimpan",JOptionPane.WARNING_MESSAGE);
            return;
        }
        System.out.println("IndikatorIHS: bayi "+noRm+" "+(baru?"didaftarkan":"ditemukan")+" di SATUSEHAT dengan NIK ibu "+nikIbu+", IHS "+ihs+" "+keteranganWilayah);
        tersimpan=true;
        JOptionPane.showMessageDialog(this,"Bayi "+(baru?"berhasil didaftarkan":"sudah terdaftar")+" di SATUSEHAT.\nIHS "+ihs
                +(keteranganWilayah.equals("")?"":"\n"+keteranganWilayah));
        dispose();
    }
}
