package modif;

import fungsi.akses;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.Timer;
import javax.swing.WindowConstants;
import javax.swing.table.DefaultTableModel;

/**
 * Daftar permintaan otorisasi Encounter untuk supervisor/IT. Dibuka dari tombol Otorisasi di Registrasi,
 * bisa dari PC mana saja. Yang boleh menyetujui/menolak hanya user yang terdaftar di
 * otorisator_encounter_satusehat; login Khanza otorisator sudah dianggap sah, tanpa kata sandi lagi.
 */
public class DlgPermintaanOtorisasi extends JDialog {
    private static DlgPermintaanOtorisasi terbuka;
    private final KwitansiUI UI=new KwitansiUI();
    private final OtorisasiEncounter otorisasi=new OtorisasiEncounter();
    private final DefaultTableModel modelMenunggu=new DefaultTableModel(
            new Object[]{"ID","No.Rawat","Pasien","Masalah Encounter","Diajukan Oleh","Alasan","Jam"},0){
        @Override
        public boolean isCellEditable(int baris,int kolom){
            return false;
        }
    };
    private final DefaultTableModel modelRiwayat=new DefaultTableModel(
            new Object[]{"ID","No.Rawat","Pasien","Status","Otorisator","Catatan","Jam"},0){
        @Override
        public boolean isCellEditable(int baris,int kolom){
            return false;
        }
    };
    private final widget.Table tbMenunggu=new widget.Table(),tbRiwayat=new widget.Table();
    private final widget.TextBox TCatatan=new widget.TextBox();
    private final widget.Label LInfo=new widget.Label();
    private final SakelarGeser sakelar=new SakelarGeser();
    private final javax.swing.JLabel judulSakelar=new javax.swing.JLabel(),ketSakelar=new javax.swing.JLabel();
    private final Timer segar;
    private String peran="";
    private java.util.List<OtorisasiEncounter.Permintaan> menungguTampil=new java.util.ArrayList<>(),riwayatTampil=new java.util.ArrayList<>();

    private DlgPermintaanOtorisasi(Window induk){
        super(induk,"Permintaan Otorisasi Encounter",ModalityType.MODELESS);
        peran=otorisasi.peran(akses.getkode());
        initComponents();
        pack();
        setLocationRelativeTo(induk);
        //diperbarui otomatis agar permintaan baru dari PC pendaftaran langsung terlihat
        segar=new Timer(10000,evt->isi());
        segar.start();
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                segar.stop();
                terbuka=null;
            }
        });
        isi();
    }

    /** Membuka form (satu saja), menampilkan yang sudah terbuka bila ada. */
    public static void buka(Component dari){
        if(terbuka!=null){
            terbuka.toFront();
            terbuka.isi();
            return;
        }
        Window induk=(dari==null)?null:javax.swing.SwingUtilities.getWindowAncestor(dari);
        terbuka=new DlgPermintaanOtorisasi(induk);
        terbuka.setVisible(true);
    }

    private void initComponents(){
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setUndecorated(true);

        widget.InternalFrame internalFrame1=new widget.InternalFrame();
        internalFrame1.setBorder(UI.judul("::[ Permintaan Otorisasi Encounter - "+(peran.equals("")?"tidak terdaftar sebagai otorisator":peran+" "+akses.getkode())+" ]::"));
        internalFrame1.setLayout(new BorderLayout(1,1));

        tbMenunggu.setModel(modelMenunggu);
        tbMenunggu.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tbMenunggu.removeColumn(tbMenunggu.getColumnModel().getColumn(0)); //kolom ID disembunyikan, tetap ada di model
        int[] lebar={110,180,260,110,220,70};
        for(int i=0;i<lebar.length;i++){
            tbMenunggu.getColumnModel().getColumn(i).setPreferredWidth(lebar[i]);
        }
        widget.ScrollPane gulung1=new widget.ScrollPane();
        gulung1.setViewportView(tbMenunggu);
        gulung1.setPreferredSize(new Dimension(950,190));

        tbRiwayat.setModel(modelRiwayat);
        tbRiwayat.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tbRiwayat.removeColumn(tbRiwayat.getColumnModel().getColumn(0)); //kolom ID disembunyikan, tetap ada di model
        //satu pilihan saja di kedua tabel, supaya jelas baris mana yang diubah/dihapus
        tbMenunggu.getSelectionModel().addListSelectionListener(evt->{
            if(!evt.getValueIsAdjusting()&&tbMenunggu.getSelectedRow()>=0){
                tbRiwayat.clearSelection();
            }
        });
        tbRiwayat.getSelectionModel().addListSelectionListener(evt->{
            if(!evt.getValueIsAdjusting()&&tbRiwayat.getSelectedRow()>=0){
                tbMenunggu.clearSelection();
            }
        });
        int[] lebar2={110,200,80,110,300,70};
        for(int i=0;i<lebar2.length;i++){
            tbRiwayat.getColumnModel().getColumn(i).setPreferredWidth(lebar2[i]);
        }
        widget.ScrollPane gulung2=new widget.ScrollPane();
        gulung2.setViewportView(tbRiwayat);
        gulung2.setPreferredSize(new Dimension(950,150));

        widget.PanelBiasa tengah=new widget.PanelBiasa();
        tengah.setLayout(new BorderLayout(1,4));
        tengah.add(gulung1,BorderLayout.NORTH);
        widget.PanelBiasa bawah=new widget.PanelBiasa();
        bawah.setLayout(new BorderLayout(1,1));
        widget.Label judulRiwayat=new widget.Label();
        judulRiwayat.setText("Sudah diputuskan hari ini :");
        judulRiwayat.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        judulRiwayat.setPreferredSize(new Dimension(200,23));
        judulRiwayat.setPreferredSize(new Dimension(190,23));
        widget.Button BtnUbah=UI.tombol("Ubah Keputusan","inventaris.png",'E',150);
        BtnUbah.setPreferredSize(new Dimension(150,26));
        BtnUbah.setToolTipText("Alt+E, ubah keputusan baris yang dipilih di tabel riwayat (setujui/tolak/cabut)");
        BtnUbah.addActionListener(evt->ubahKeputusan());
        widget.Button BtnHapus=UI.tombol("Hapus","stop_f2.png",'H',100);
        BtnHapus.setPreferredSize(new Dimension(100,26));
        BtnHapus.setToolTipText("Alt+H, hapus baris yang dipilih (menunggu atau riwayat). Hanya peran IT.");
        BtnHapus.addActionListener(evt->hapusBaris());
        BtnUbah.setEnabled(!peran.equals(""));
        BtnHapus.setEnabled(peran.equals("IT"));
        widget.PanelBiasa barisRiwayat=new widget.PanelBiasa();
        barisRiwayat.setLayout(new FlowLayout(FlowLayout.LEFT,5,2));
        barisRiwayat.add(judulRiwayat);
        barisRiwayat.add(BtnUbah);
        barisRiwayat.add(BtnHapus);
        bawah.add(barisRiwayat,BorderLayout.NORTH);
        bawah.add(gulung2,BorderLayout.CENTER);
        tengah.add(bawah,BorderLayout.CENTER);

        widget.panelisi panelTombol=new widget.panelisi();
        panelTombol.setPreferredSize(new Dimension(100,56));
        panelTombol.setLayout(new FlowLayout(FlowLayout.LEFT,5,9));
        widget.Label lCatatan=new widget.Label();
        lCatatan.setText("Catatan :");
        lCatatan.setPreferredSize(new Dimension(55,23));
        TCatatan.setPreferredSize(new Dimension(260,23));
        widget.Button BtnSetuju=UI.tombol("Setujui","save-16x16.png",'S',110);
        BtnSetuju.addActionListener(evt->putuskan(true));
        widget.Button BtnTolak=UI.tombol("Tolak","Cancel-2-16x16.png",'T',100);
        BtnTolak.addActionListener(evt->putuskan(false));
        widget.Button BtnSegar=UI.tombol("Segarkan","Search-16x16.png",'R',110);
        BtnSegar.addActionListener(evt->isi());
        widget.Button BtnTindakLanjut=UI.tombol("Tindak Lanjut","34.png",'L',130);
        BtnTindakLanjut.setToolTipText("Alt+L, daftar otorisasi yang sudah disetujui: perbaiki data dan kirim ulang Encounter");
        BtnTindakLanjut.addActionListener(evt->DlgTindakLanjutOtorisasi.buka(this));
        BtnTindakLanjut.setEnabled(!peran.equals(""));
        widget.Button BtnTutup=UI.tombol("Keluar","exit.png",'K',100);
        BtnTutup.addActionListener(evt->dispose());
        LInfo.setPreferredSize(new Dimension(90,23));
        LInfo.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        panelTombol.add(lCatatan);
        panelTombol.add(TCatatan);
        panelTombol.add(BtnSetuju);
        panelTombol.add(BtnTolak);
        panelTombol.add(BtnSegar);
        panelTombol.add(BtnTindakLanjut);
        panelTombol.add(BtnTutup);
        panelTombol.add(LInfo);
        BtnSetuju.setEnabled(!peran.equals(""));
        BtnTolak.setEnabled(!peran.equals(""));

        //sakelar Encounter TPP : geser hijau = aktif, abu-abu = mati, hanya peran IT yang bisa mengubah
        javax.swing.JPanel panelSakelar=new javax.swing.JPanel(new BorderLayout(12,0));
        panelSakelar.setOpaque(false);
        panelSakelar.setBorder(javax.swing.BorderFactory.createCompoundBorder(
                javax.swing.BorderFactory.createMatteBorder(0,0,1,0,new java.awt.Color(225,230,220)),
                javax.swing.BorderFactory.createEmptyBorder(8,12,8,12)));
        javax.swing.JPanel sisiSakelar=new javax.swing.JPanel(new java.awt.GridBagLayout());
        sisiSakelar.setOpaque(false);
        sisiSakelar.add(sakelar);
        sakelar.setEnabled(peran.equals("IT"));
        sakelar.setToolTipText(peran.equals("IT")?"Klik untuk menyalakan/mematikan Encounter TPP di semua PC":"Hanya otorisator berperan IT yang boleh mengubah");
        sakelar.saatKlik(()->ubahSakelar());
        judulSakelar.setFont(new java.awt.Font("Tahoma",1,13));
        ketSakelar.setFont(new java.awt.Font("Tahoma",0,11));
        ketSakelar.setForeground(new java.awt.Color(100,100,100));
        javax.swing.JPanel teksSakelar=new javax.swing.JPanel();
        teksSakelar.setOpaque(false);
        teksSakelar.setLayout(new javax.swing.BoxLayout(teksSakelar,javax.swing.BoxLayout.Y_AXIS));
        teksSakelar.add(judulSakelar);
        teksSakelar.add(javax.swing.Box.createVerticalStrut(2));
        teksSakelar.add(ketSakelar);
        panelSakelar.add(sisiSakelar,BorderLayout.WEST);
        panelSakelar.add(teksSakelar,BorderLayout.CENTER);
        tampilSakelar();
        internalFrame1.add(panelSakelar,BorderLayout.PAGE_START);
        internalFrame1.add(tengah,BorderLayout.CENTER);
        internalFrame1.add(panelTombol,BorderLayout.PAGE_END);
        setContentPane(internalFrame1);
        getRootPane().registerKeyboardAction(evt->dispose(),KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE,0),JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    private void isi(){
        tampilSakelar();
        int pilihId=-1;
        int baris=tbMenunggu.getSelectedRow();
        if(baris>=0){
            pilihId=(Integer)modelMenunggu.getValueAt(tbMenunggu.convertRowIndexToModel(baris),0);
        }
        int pilihRiwayat=-1;
        int barisRiwayatPilih=tbRiwayat.getSelectedRow();
        if(barisRiwayatPilih>=0){
            pilihRiwayat=(Integer)modelRiwayat.getValueAt(tbRiwayat.convertRowIndexToModel(barisRiwayatPilih),0);
        }
        modelMenunggu.setRowCount(0);
        List<OtorisasiEncounter.Permintaan> daftar=otorisasi.menunggu();
        menungguTampil=daftar;
        for(OtorisasiEncounter.Permintaan p:daftar){
            modelMenunggu.addRow(new Object[]{p.id,tampilKunci(p),p.nmPasien,p.pesanGagal,p.dimintaOleh,p.alasan,jam(p.waktuDiminta)});
        }
        for(int i=0;i<modelMenunggu.getRowCount();i++){
            if(pilihId==(Integer)modelMenunggu.getValueAt(i,0)){
                tbMenunggu.setRowSelectionInterval(i,i);
            }
        }
        modelRiwayat.setRowCount(0);
        riwayatTampil=otorisasi.riwayatHariIni();
        for(OtorisasiEncounter.Permintaan p:riwayatTampil){
            modelRiwayat.addRow(new Object[]{p.id,tampilKunci(p),p.nmPasien,p.status,p.idOtorisator,p.catatan,jam(p.waktuOtorisasi.equals("")?p.waktuDiminta:p.waktuOtorisasi)});
        }
        for(int i=0;i<modelRiwayat.getRowCount();i++){
            if(pilihRiwayat==(Integer)modelRiwayat.getValueAt(i,0)){
                tbRiwayat.setRowSelectionInterval(i,i);
            }
        }
        LInfo.setText(daftar.size()+" menunggu");
    }

    private void putuskan(boolean setuju){
        if(peran.equals("")){
            JOptionPane.showMessageDialog(this,"User "+akses.getkode()+" tidak terdaftar sebagai otorisator.","Otorisasi Encounter",JOptionPane.WARNING_MESSAGE);
            return;
        }
        int baris=tbMenunggu.getSelectedRow();
        if(baris<0){
            JOptionPane.showMessageDialog(this,"Pilih dulu permintaan di daftar.","Otorisasi Encounter",JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int modelBaris=tbMenunggu.convertRowIndexToModel(baris);
        int id=(Integer)modelMenunggu.getValueAt(modelBaris,0);
        String noRawat=modelMenunggu.getValueAt(modelBaris,1).toString();
        String nama=modelMenunggu.getValueAt(modelBaris,2).toString();
        if(JOptionPane.showConfirmDialog(this,(setuju?"Setujui":"Tolak")+" No.Rawat "+noRawat+" ("+nama+")?",
                "Otorisasi Encounter",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION){
            return;
        }
        if(!otorisasi.putuskan(id,setuju,akses.getkode(),peran,TCatatan.getText())){
            JOptionPane.showMessageDialog(this,"Permintaan sudah diputuskan orang lain atau gagal disimpan.","Otorisasi Encounter",JOptionPane.WARNING_MESSAGE);
        }
        TCatatan.setText("");
        isi();
    }

    /** Baris terpilih di salah satu tabel; null bila tidak ada yang dipilih. */
    private OtorisasiEncounter.Permintaan terpilih(boolean riwayat){
        widget.Table tabel=riwayat?tbRiwayat:tbMenunggu;
        DefaultTableModel model=riwayat?modelRiwayat:modelMenunggu;
        int baris=tabel.getSelectedRow();
        if(baris<0){
            return null;
        }
        int id=(Integer)model.getValueAt(tabel.convertRowIndexToModel(baris),0);
        for(OtorisasiEncounter.Permintaan p:riwayat?riwayatTampil:menungguTampil){
            if(p.id==id){
                return p;
            }
        }
        return null;
    }

    private void ubahKeputusan(){
        OtorisasiEncounter.Permintaan p=terpilih(true);
        if(p==null){
            JOptionPane.showMessageDialog(this,"Pilih dulu baris di tabel \"Sudah diputuskan hari ini\".\nPermintaan yang masih menunggu diputuskan dengan tombol Setujui/Tolak.","Otorisasi Encounter",JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        java.util.List<String> pilihan=new java.util.ArrayList<>();
        for(String st:new String[]{"AKTIF","DITOLAK","DICABUT"}){
            if(!st.equals(p.status)){
                pilihan.add(st);
            }
        }
        Object baru=JOptionPane.showInputDialog(this,"Keputusan "+tampilKunci(p)+" ("+p.nmPasien+") sekarang "+p.status
                +".\nUbah menjadi (AKTIF = disetujui, DITOLAK = ditolak, DICABUT = dibatalkan) :",
                "Ubah Keputusan",JOptionPane.QUESTION_MESSAGE,null,pilihan.toArray(),pilihan.get(0));
        if(baru==null){
            return;
        }
        if(!otorisasi.ubahKeputusan(p.id,baru.toString(),akses.getkode(),peran,TCatatan.getText())){
            JOptionPane.showMessageDialog(this,"Gagal mengubah keputusan.","Otorisasi Encounter",JOptionPane.WARNING_MESSAGE);
        }
        TCatatan.setText("");
        isi();
    }

    private void hapusBaris(){
        OtorisasiEncounter.Permintaan p=terpilih(true);
        if(p==null){
            p=terpilih(false);
        }
        if(p==null){
            JOptionPane.showMessageDialog(this,"Pilih dulu baris yang akan dihapus.","Otorisasi Encounter",JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        if(JOptionPane.showConfirmDialog(this,"Hapus permanen baris ini?\n\n"+tampilKunci(p)+" - "+p.nmPasien+"\nStatus "+p.status
                +(p.status.equals("AKTIF")?"\n\nIzin yang sedang berlaku ikut hilang: proses yang tadinya boleh lanjut akan terkunci lagi.":"")
                +"\n\nBaris yang dihapus tidak bisa dikembalikan (hanya tercatat di log aplikasi).",
                "Hapus Otorisasi",JOptionPane.YES_NO_OPTION,JOptionPane.WARNING_MESSAGE)!=JOptionPane.YES_OPTION){
            return;
        }
        if(!otorisasi.hapus(p,akses.getkode())){
            JOptionPane.showMessageDialog(this,"Gagal menghapus.","Otorisasi Encounter",JOptionPane.WARNING_MESSAGE);
        }
        isi();
    }

    private void tampilSakelar(){
        boolean hidup=SettingEncounterTPP.aktif();
        sakelar.setHidup(hidup);
        judulSakelar.setText(hidup?"Encounter TPP AKTIF":"Encounter TPP MATI");
        judulSakelar.setForeground(hidup?new java.awt.Color(27,128,65):new java.awt.Color(110,110,110));
        ketSakelar.setText("Berlaku untuk semua PC. Cetak Barcode RM dan Bridging SEP "
                +(hidup?"dicek ke SATUSEHAT.":"berjalan tanpa pengecekan SATUSEHAT.")
                +(peran.equals("IT")?"":" Hanya peran IT yang dapat mengubah."));
    }

    private void ubahSakelar(){
        boolean nyalakan=!SettingEncounterTPP.aktif();
        String akibat=nyalakan
                ?"Encounter TPP akan DIAKTIFKAN untuk semua PC (pengecekan saat cetak barcode dan Bridging SEP berlaku).\nLampu IHS/Encounter muncul di PC yang aplikasinya dibuka ulang."
                :"Encounter TPP akan DIMATIKAN untuk semua PC: cetak barcode dan Bridging SEP bebas tanpa pengecekan SATUSEHAT.";
        if(JOptionPane.showConfirmDialog(this,akibat+"\n\nLanjutkan?","Sakelar Encounter TPP",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION){
            return;
        }
        if(!SettingEncounterTPP.ubah(nyalakan,akses.getkode())){
            JOptionPane.showMessageDialog(this,"Gagal mengubah sakelar. Pastikan tabel setting_encounter_tpp sudah dibuat.","Sakelar Encounter TPP",JOptionPane.WARNING_MESSAGE);
        }
        tampilSakelar();
    }

    /** Izin IHS_PASIEN belum punya No.Rawat (registrasi belum tersimpan), ditampilkan sebagai RM. */
    private static String tampilKunci(OtorisasiEncounter.Permintaan p){
        return p.jenis.equals(OtorisasiEncounter.IHS_PASIEN)?"RM "+p.noRm+" (IHS)":p.noRawat;
    }

    private static String jam(String waktu){
        return (waktu!=null&&waktu.length()>=16)?waktu.substring(11,16):waktu;
    }
}
