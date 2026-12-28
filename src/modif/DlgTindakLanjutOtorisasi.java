package modif;

import fungsi.WarnaTable;
import fungsi.akses;
import fungsi.koneksiDB;
import fungsi.validasi;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.KeyStroke;
import javax.swing.SwingWorker;
import javax.swing.WindowConstants;
import javax.swing.table.DefaultTableModel;

/**
 * Tindak lanjut otorisasi Encounter untuk supervisor/IT : daftar registrasi yang sudah disetujui dilanjutkan tanpa
 * Encounter (ENCOUNTER per No.Rawat, IHS_PASIEN per pasien per hari), supaya datanya diperbaiki lalu Encounter
 * dicoba kirim lagi. Kirim ulang memakai jam registrasi sebagai waktu mulai kunjungan, hasilnya disimpan ke
 * satu_sehat_encounter seperti pengiriman dari loket. Dibuka dari form Permintaan Otorisasi.
 */
public class DlgTindakLanjutOtorisasi extends JDialog {
    private static DlgTindakLanjutOtorisasi terbuka;
    private static final int K_PILIH=0,K_ID=1,K_TANGGAL=2,K_JENIS=3,K_NORAWAT=4,K_NORM=5,K_PASIEN=6,K_UNIT=7,K_LANJUT=8,
            K_ALASAN=9,K_MASALAH=10,K_OTORISATOR=11,K_ENCOUNTER=12,K_HASIL=13;
    private final KwitansiUI UI=new KwitansiUI();
    private final validasi Valid=new validasi();
    private final EncounterTPP encounter=new EncounterTPP();
    private final DefaultTableModel tabMode=new DefaultTableModel(new Object[]{
            "P","ID","Tgl.Disetujui","Jenis","No.Rawat","No.RM","Nama Pasien","Unit","Stts Lanjut",
            "Alasan Pengajuan","Masalah Awal","Otorisator","ID Encounter","Hasil Kirim Ulang"},0){
        @Override
        public boolean isCellEditable(int baris,int kolom){
            return kolom==K_PILIH;
        }
        @Override
        public Class<?> getColumnClass(int kolom){
            return kolom==K_PILIH?Boolean.class:String.class;
        }
    };
    private final widget.Table tbData=new widget.Table();
    private final widget.Tanggal DTPCari1=new widget.Tanggal(),DTPCari2=new widget.Tanggal();
    private final widget.ComboBox CmbJenis=new widget.ComboBox(),CmbStatus=new widget.ComboBox();
    private final widget.TextBox TCari=new widget.TextBox();
    private final widget.Label LCount=new widget.Label();
    private widget.Button BtnKirim,BtnPerbaiki,BtnAll,BtnCari;
    private boolean mengirim=false;

    private DlgTindakLanjutOtorisasi(Window induk){
        super(induk,"Tindak Lanjut Otorisasi Encounter",ModalityType.MODELESS);
        initComponents();
        if(induk!=null&&induk.getWidth()>200){
            setSize(induk.getWidth()-40,induk.getHeight()-40);
        }else{
            setSize(1150,620);
        }
        setLocationRelativeTo(induk);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                terbuka=null;
            }
        });
        tampil();
    }

    /** Membuka form (satu saja), hanya untuk user yang terdaftar sebagai otorisator. */
    public static void buka(Component dari){
        if(new OtorisasiEncounter().peran(akses.getkode()).equals("")){
            JOptionPane.showMessageDialog(dari,"User "+akses.getkode()+" tidak terdaftar sebagai otorisator.","Tindak Lanjut Otorisasi",JOptionPane.WARNING_MESSAGE);
            return;
        }
        if(terbuka!=null){
            terbuka.toFront();
            terbuka.tampil();
            return;
        }
        Window induk=(dari==null)?null:javax.swing.SwingUtilities.getWindowAncestor(dari);
        terbuka=new DlgTindakLanjutOtorisasi(induk);
        terbuka.setVisible(true);
    }

    private void initComponents(){
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setUndecorated(true);

        widget.InternalFrame internalFrame1=new widget.InternalFrame();
        internalFrame1.setBorder(UI.judul("::[ Tindak Lanjut Otorisasi Encounter Satu Sehat ]::"));
        internalFrame1.setLayout(new BorderLayout(1,1));

        tbData.setModel(tabMode);
        tbData.setAutoResizeMode(javax.swing.JTable.AUTO_RESIZE_OFF);
        tbData.setDefaultRenderer(Object.class,new WarnaTable());
        int[] lebar={20,0,110,80,120,65,170,120,70,220,280,70,230,280};
        for(int i=0;i<lebar.length;i++){
            tbData.getColumnModel().getColumn(i).setPreferredWidth(lebar[i]);
        }
        //kolom ID disembunyikan, tetap ada di model
        tbData.getColumnModel().getColumn(K_ID).setMinWidth(0);
        tbData.getColumnModel().getColumn(K_ID).setMaxWidth(0);

        javax.swing.JPopupMenu menuPilih=new javax.swing.JPopupMenu();
        javax.swing.JMenuItem ppPilihSemua=new javax.swing.JMenuItem("Pilih Semua Belum Terkirim");
        ppPilihSemua.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/category.png")));
        ppPilihSemua.addActionListener(evt->pilihSemua(true));
        javax.swing.JMenuItem ppBersihkan=new javax.swing.JMenuItem("Hilangkan Pilihan");
        ppBersihkan.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/category.png")));
        ppBersihkan.addActionListener(evt->pilihSemua(false));
        javax.swing.JMenuItem ppDataPasien=new javax.swing.JMenuItem("Data Pasien (Cek / Ubah)");
        ppDataPasien.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/category.png")));
        ppDataPasien.addActionListener(evt->bukaDataPasien());
        javax.swing.JMenuItem ppPerbaiki=new javax.swing.JMenuItem("Perbaiki IHS");
        ppPerbaiki.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/category.png")));
        ppPerbaiki.addActionListener(evt->perbaiki());
        for(javax.swing.JMenuItem item:new javax.swing.JMenuItem[]{ppDataPasien,ppPerbaiki,null,ppPilihSemua,ppBersihkan}){
            if(item==null){
                menuPilih.addSeparator();
                continue;
            }
            item.setFont(new java.awt.Font("Tahoma",0,11));
            item.setForeground(new java.awt.Color(50,50,50));
            menuPilih.add(item);
        }
        //klik kanan ikut memilih baris di bawah kursor, supaya menu bekerja pada pasien yang diklik
        tbData.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mousePressed(java.awt.event.MouseEvent evt) {
                if(javax.swing.SwingUtilities.isRightMouseButton(evt)){
                    int baris=tbData.rowAtPoint(evt.getPoint());
                    if(baris>=0){
                        tbData.setRowSelectionInterval(baris,baris);
                    }
                }
            }
        });
        tbData.setComponentPopupMenu(menuPilih);
        widget.ScrollPane Scroll=new widget.ScrollPane();
        Scroll.setOpaque(true);
        Scroll.setComponentPopupMenu(menuPilih);
        Scroll.setViewportView(tbData);
        internalFrame1.add(Scroll,BorderLayout.CENTER);

        //baris filter : sama dengan form Pengiriman Data Encounter Satu Sehat
        widget.panelisi panelGlass9=new widget.panelisi();
        panelGlass9.setPreferredSize(new Dimension(44,44));
        panelGlass9.setLayout(new FlowLayout(FlowLayout.LEFT,5,9));
        panelGlass9.add(label("Tgl.Pengajuan :",85));
        for(widget.Tanggal t:new widget.Tanggal[]{DTPCari1,DTPCari2}){
            t.setDisplayFormat("dd-MM-yyyy");
            t.setDate(new java.util.Date());
            t.setOpaque(false);
            t.setPreferredSize(new Dimension(95,23));
        }
        //bawaan 7 hari terakhir supaya data kemarin yang belum tuntas ikut tampil
        DTPCari1.setDate(new java.util.Date(System.currentTimeMillis()-6L*24*60*60*1000));
        panelGlass9.add(DTPCari1);
        panelGlass9.add(label("s.d.",24,javax.swing.SwingConstants.CENTER));
        panelGlass9.add(DTPCari2);
        panelGlass9.add(label("Jenis :",45));
        CmbJenis.setModel(new javax.swing.DefaultComboBoxModel<>(new String[]{"Semua","ENCOUNTER","IHS_PASIEN"}));
        CmbJenis.setPreferredSize(new Dimension(105,23));
        panelGlass9.add(CmbJenis);
        panelGlass9.add(label("Encounter :",65));
        CmbStatus.setModel(new javax.swing.DefaultComboBoxModel<>(new String[]{"Belum Terkirim","Sudah Terkirim","Semua"}));
        CmbStatus.setPreferredSize(new Dimension(115,23));
        panelGlass9.add(CmbStatus);
        panelGlass9.add(label("Key Word :",65));
        TCari.setPreferredSize(new Dimension(190,23));
        TCari.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override
            public void keyPressed(java.awt.event.KeyEvent evt) {
                if(evt.getKeyCode()==java.awt.event.KeyEvent.VK_ENTER){
                    tampil();
                }
            }
        });
        panelGlass9.add(TCari);
        BtnCari=new widget.Button();
        BtnCari.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/accept.png")));
        BtnCari.setMnemonic('6');
        BtnCari.setToolTipText("Alt+6");
        BtnCari.setPreferredSize(new Dimension(28,23));
        BtnCari.addActionListener(evt->tampil());
        panelGlass9.add(BtnCari);
        CmbJenis.addItemListener(evt->{ if(evt.getStateChange()==java.awt.event.ItemEvent.SELECTED){ tampil(); } });
        CmbStatus.addItemListener(evt->{ if(evt.getStateChange()==java.awt.event.ItemEvent.SELECTED){ tampil(); } });

        //baris tombol
        widget.panelisi panelGlass8=new widget.panelisi();
        panelGlass8.setPreferredSize(new Dimension(44,44));
        panelGlass8.setLayout(new FlowLayout(FlowLayout.LEFT,5,9));
        BtnPerbaiki=UI.tombol("Perbaiki IHS","inventaris.png",'P',125);
        BtnPerbaiki.setToolTipText("Alt+P, buka Perbaikan IHS (NIK / daftarkan pasien ke SATUSEHAT) untuk baris yang dipilih");
        BtnPerbaiki.addActionListener(evt->perbaiki());
        BtnKirim=UI.tombol("Kirim Ulang","34.png",'I',125);
        BtnKirim.setToolTipText("Alt+I, kirim ulang Encounter baris yang dicentang (atau baris yang dipilih bila tidak ada yang dicentang)");
        BtnKirim.addActionListener(evt->kirimUlang());
        BtnAll=UI.tombol("Semua","Search-16x16.png",'M',100);
        BtnAll.addActionListener(evt->{
            TCari.setText("");
            CmbJenis.setSelectedIndex(0);
            CmbStatus.setSelectedIndex(0);
            tampil();
        });
        widget.Button BtnKeluar=UI.tombol("Keluar","exit.png",'K',100);
        BtnKeluar.addActionListener(evt->dispose());
        panelGlass8.add(BtnPerbaiki);
        panelGlass8.add(BtnKirim);
        panelGlass8.add(BtnAll);
        panelGlass8.add(BtnKeluar);
        panelGlass8.add(label("Record :",53));
        LCount.setText("0");
        LCount.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        LCount.setPreferredSize(new Dimension(60,23));
        panelGlass8.add(LCount);

        widget.PanelBiasa jPanel3=new widget.PanelBiasa();
        jPanel3.setOpaque(false);
        jPanel3.setPreferredSize(new Dimension(44,100));
        jPanel3.setLayout(new BorderLayout(1,1));
        jPanel3.add(panelGlass9,BorderLayout.PAGE_START);
        jPanel3.add(panelGlass8,BorderLayout.CENTER);
        internalFrame1.add(jPanel3,BorderLayout.PAGE_END);
        setContentPane(internalFrame1);
        getRootPane().registerKeyboardAction(evt->dispose(),KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE,0),JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    private widget.Label label(String teks,int lebar){
        return label(teks,lebar,javax.swing.SwingConstants.RIGHT);
    }

    private widget.Label label(String teks,int lebar,int rata){
        widget.Label label=new widget.Label();
        label.setText(teks);
        label.setHorizontalAlignment(rata);
        label.setPreferredSize(new Dimension(lebar,23));
        return label;
    }

    /**
     * Otorisasi AKTIF beserta registrasinya : ENCOUNTER lewat No.Rawat, IHS_PASIEN lewat No.RM + tanggal pengajuan
     * (satu baris per registrasi hari itu; pasien yang belum didaftarkan tampil dengan No.Rawat "-").
     */
    private void tampil(){
        if(mengirim){
            return;
        }
        tabMode.setRowCount(0);
        String kolom="o.id,o.jenis,ifnull(o.waktu_otorisasi,o.waktu_diminta) as tgl,ifnull(o.id_otorisator,'') as otorisator,"
                +"ifnull(o.alasan,'') as alasan,ifnull(o.pesan_gagal,'') as masalah,o.waktu_diminta,";
        String sql="select * from ("
                +"select "+kolom+"r.no_rawat,r.no_rkm_medis,pasien.nm_pasien,ifnull(poliklinik.nm_poli,'') as unit,r.status_lanjut,"
                +"ifnull(satu_sehat_encounter.id_encounter,'') as id_encounter from otorisasi_encounter_satusehat o "
                +"inner join reg_periksa r on r.no_rawat=o.no_rawat inner join pasien on pasien.no_rkm_medis=r.no_rkm_medis "
                +"left join poliklinik on poliklinik.kd_poli=r.kd_poli left join satu_sehat_encounter on satu_sehat_encounter.no_rawat=r.no_rawat "
                +"where o.jenis='ENCOUNTER' and o.status='AKTIF' and date(o.waktu_diminta) between ? and ? "
                +"union all "
                +"select "+kolom+"ifnull(r.no_rawat,'-'),o.no_rkm_medis,pasien.nm_pasien,ifnull(poliklinik.nm_poli,'Belum didaftarkan') as unit,"
                +"ifnull(r.status_lanjut,'-'),ifnull(satu_sehat_encounter.id_encounter,'') from otorisasi_encounter_satusehat o "
                +"inner join pasien on pasien.no_rkm_medis=o.no_rkm_medis "
                +"left join reg_periksa r on r.no_rkm_medis=o.no_rkm_medis and r.tgl_registrasi=date(o.waktu_diminta) "
                +"left join poliklinik on poliklinik.kd_poli=r.kd_poli left join satu_sehat_encounter on satu_sehat_encounter.no_rawat=r.no_rawat "
                +"where o.jenis='IHS_PASIEN' and o.status='AKTIF' and date(o.waktu_diminta) between ? and ?"
                +") x where (?='Semua' or x.jenis=?) "
                +"and (?='Semua' or (?='Sudah Terkirim' and x.id_encounter<>'') or (?='Belum Terkirim' and x.id_encounter='')) "
                +"and (x.no_rawat like ? or x.no_rkm_medis like ? or x.nm_pasien like ? or x.alasan like ? or x.masalah like ? or x.otorisator like ?) "
                +"order by x.waktu_diminta desc,x.no_rawat";
        String tgl1=Valid.SetTgl(DTPCari1.getSelectedItem()+""),tgl2=Valid.SetTgl(DTPCari2.getSelectedItem()+"");
        String jenis=CmbJenis.getSelectedItem().toString(),status=CmbStatus.getSelectedItem().toString(),cari="%"+TCari.getText().trim()+"%";
        try(PreparedStatement ps=koneksiDB.condb().prepareStatement(sql)){
            int i=1;
            ps.setString(i++,tgl1);
            ps.setString(i++,tgl2);
            ps.setString(i++,tgl1);
            ps.setString(i++,tgl2);
            ps.setString(i++,jenis);
            ps.setString(i++,jenis);
            ps.setString(i++,status);
            ps.setString(i++,status);
            ps.setString(i++,status);
            for(int j=0;j<6;j++){
                ps.setString(i++,cari);
            }
            try(ResultSet rs=ps.executeQuery()){
                while(rs.next()){
                    String tgl=rs.getString("tgl");
                    tabMode.addRow(new Object[]{false,rs.getString("id"),tgl!=null&&tgl.length()>=16?tgl.substring(0,16):tgl,
                        rs.getString("jenis"),rs.getString("no_rawat"),rs.getString("no_rkm_medis"),rs.getString("nm_pasien"),
                        rs.getString("unit"),rs.getString("status_lanjut"),rs.getString("alasan"),rs.getString("masalah"),
                        rs.getString("otorisator"),rs.getString("id_encounter"),""});
                }
            }
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
        }
        LCount.setText(""+tabMode.getRowCount());
    }

    private void pilihSemua(boolean pilih){
        for(int i=0;i<tabMode.getRowCount();i++){
            boolean belum=tabMode.getValueAt(i,K_ENCOUNTER).toString().equals("")&&!tabMode.getValueAt(i,K_NORAWAT).toString().equals("-");
            tabMode.setValueAt(pilih&&belum,i,K_PILIH);
        }
    }

    /** Baris dicentang; bila tidak ada, baris yang dipilih. Indeks model. */
    private List<Integer> barisDipilih(){
        List<Integer> daftar=new ArrayList<>();
        for(int i=0;i<tabMode.getRowCount();i++){
            if(Boolean.TRUE.equals(tabMode.getValueAt(i,K_PILIH))){
                daftar.add(i);
            }
        }
        if(daftar.isEmpty()&&tbData.getSelectedRow()>=0){
            daftar.add(tbData.convertRowIndexToModel(tbData.getSelectedRow()));
        }
        return daftar;
    }

    private void perbaiki(){
        if(tbData.getSelectedRow()<0){
            JOptionPane.showMessageDialog(this,"Pilih dulu baris pasien di tabel.","Tindak Lanjut Otorisasi",JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int baris=tbData.convertRowIndexToModel(tbData.getSelectedRow());
        String rm=tabMode.getValueAt(baris,K_NORM).toString();
        if(DlgQuickFixIHSTPP.buka(this,rm)){
            tabMode.setValueAt("IHS diperbaiki, silakan Kirim Ulang",baris,K_HASIL);
        }
    }

    /** Membuka Data Pasien untuk pasien terpilih, langsung di form ubah (sama dengan menu Update Data Pasien di Registrasi). */
    private void bukaDataPasien(){
        if(tbData.getSelectedRow()<0){
            JOptionPane.showMessageDialog(this,"Pilih dulu baris pasien di tabel.","Tindak Lanjut Otorisasi",JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        final int baris=tbData.convertRowIndexToModel(tbData.getSelectedRow());
        String rm=tabMode.getValueAt(baris,K_NORM).toString();
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        simrskhanza.DlgPasien pasien=new simrskhanza.DlgPasien(null,false);
        pasien.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                //data pasien bisa berubah (NIK, tanggal lahir) : petugas lanjut ke Perbaiki IHS / Kirim Ulang
                if(baris<tabMode.getRowCount()&&tabMode.getValueAt(baris,K_HASIL).toString().equals("")){
                    tabMode.setValueAt("Data pasien dibuka, lanjut Perbaiki IHS / Kirim Ulang",baris,K_HASIL);
                }
            }
        });
        pasien.isCek();
        pasien.setPasienUbah(rm);
        pasien.setSize(getWidth()-20,getHeight()-20);
        pasien.setLocationRelativeTo(this);
        setCursor(Cursor.getDefaultCursor());
        pasien.setVisible(true);
    }

    private void kirimUlang(){
        List<Integer> daftar=barisDipilih();
        if(daftar.isEmpty()){
            JOptionPane.showMessageDialog(this,"Centang atau pilih dulu registrasi yang akan dikirim ulang.","Tindak Lanjut Otorisasi",JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        if(JOptionPane.showConfirmDialog(this,"Kirim ulang Encounter untuk "+daftar.size()+" registrasi?","Tindak Lanjut Otorisasi",
                JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION){
            return;
        }
        //data dibaca di thread tampilan (koneksi database dipakai bersama), background hanya memanggil SATUSEHAT
        final List<Integer> barisKirim=new ArrayList<>();
        final List<EncounterTPP.Data> dataKirim=new ArrayList<>();
        for(int baris:daftar){
            String noRawat=tabMode.getValueAt(baris,K_NORAWAT).toString();
            if(noRawat.equals("-")){
                tabMode.setValueAt("Pasien belum didaftarkan",baris,K_HASIL);
                continue;
            }
            EncounterTPP.Data data=null;
            try{
                data=encounter.baca(noRawat);
            }catch(Exception e){
                System.out.println("Notifikasi : "+e);
            }
            String alasan=encounter.siapKirimUlang(data);
            if(!alasan.equals("")){
                if(data!=null&&!data.idEncounter.equals("")){
                    tabMode.setValueAt(data.idEncounter,baris,K_ENCOUNTER);
                }
                tabMode.setValueAt(alasan,baris,K_HASIL);
                continue;
            }
            tabMode.setValueAt("Mengirim...",baris,K_HASIL);
            barisKirim.add(baris);
            dataKirim.add(data);
        }
        if(dataKirim.isEmpty()){
            return;
        }
        aturSibuk(true);
        new SwingWorker<Void,Object[]>() {
            @Override
            protected Void doInBackground() {
                for(int i=0;i<dataKirim.size();i++){
                    publish(new Object[]{barisKirim.get(i),dataKirim.get(i),EncounterTPP.kirimSekarang(dataKirim.get(i))});
                }
                return null;
            }
            @Override
            protected void process(List<Object[]> hasilList) {
                for(Object[] h:hasilList){
                    int baris=(Integer)h[0];
                    EncounterTPP.Data data=(EncounterTPP.Data)h[1];
                    EncounterSatuSehat.Hasil hasil=(EncounterSatuSehat.Hasil)h[2];
                    if(hasil.isTerbit()){
                        encounter.simpanKirimUlang(data.kunjungan.noRawat,hasil.idEncounter);
                        tabMode.setValueAt(hasil.idEncounter,baris,K_ENCOUNTER);
                        tabMode.setValueAt("Terkirim",baris,K_HASIL);
                    }else{
                        tabMode.setValueAt((hasil.gangguan?"Gangguan: ":"Gagal: ")+hasil.pesan.replace('\n',' '),baris,K_HASIL);
                    }
                    tabMode.setValueAt(false,baris,K_PILIH);
                }
            }
            @Override
            protected void done() {
                aturSibuk(false);
            }
        }.execute();
    }

    private void aturSibuk(boolean sibuk){
        mengirim=sibuk;
        BtnKirim.setEnabled(!sibuk);
        BtnPerbaiki.setEnabled(!sibuk);
        BtnAll.setEnabled(!sibuk);
        BtnCari.setEnabled(!sibuk);
        setCursor(sibuk?Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR):Cursor.getDefaultCursor());
    }
}
