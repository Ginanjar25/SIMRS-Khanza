/*
 * To change this template, choose Tools | Templates
 * and open the template in the editor.
 */

/*
 * DlgRujuk.java
 *
 * Created on 31 Mei 10, 20:19:56
 */

package modif;

import bridging.ApiBPJS;
import bridging.BPJSCekReferensiFaskes;
import bridging.BPJSCekReferensiPenyakit;
import bridging.BPJSCekReferensiPoli;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fungsi.WarnaTable;
import fungsi.batasInput;
import fungsi.koneksiDB;
import fungsi.sekuel;
import fungsi.validasi;
import fungsi.akses;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.WindowEvent;
import java.awt.event.WindowListener;
import java.net.URI;
import java.security.SecureRandom;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import javax.net.ssl.SSLContext;
import javax.net.ssl.X509TrustManager;
import javax.swing.JOptionPane;
import javax.swing.JTable;
import javax.swing.event.DocumentEvent;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableColumn;
import org.apache.http.client.methods.HttpEntityEnclosingRequestBase;
import org.apache.http.client.methods.HttpUriRequest;
import org.apache.http.conn.scheme.Scheme;
import org.apache.http.conn.ssl.SSLSocketFactory;
import org.junit.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;


/**
 * Rujuk Keluar BPJS terintegrasi Satu Sehat (RSPW), salinan bridging.BPJSRujukanKeluar.
 * Dibuka dari DlgReg menu Bridging > Rujuk Keluar BPJS Satu Sehat. Tipe Rujukan Penuh memakai kriteria dan
 * faskes Satu Sehat lewat RujukanSatuSehatVClaim (service vclaim-sisrute-rest), Partial/Rujuk Balik sama dengan form asli.
 * bridging.BPJSRujukanKeluar tetap asli agar mudah disamakan dengan upstream.
 */
public final class BPJSRujukanKeluarSatuSehat extends javax.swing.JDialog {
    private final DefaultTableModel tabMode;
    private Connection koneksi=koneksiDB.condb();
    private sekuel Sequel=new sekuel();
    private validasi Valid=new validasi();
    private PreparedStatement ps;
    private ResultSet rs;
    private int i=0;
    private ApiBPJS api=new ApiBPJS();
    private Date date = new Date();
    private BPJSCekReferensiFaskes faskes=new BPJSCekReferensiFaskes(null,false);
    private BPJSCekReferensiPenyakit penyakit=new BPJSCekReferensiPenyakit(null,false);
    private BPJSCekReferensiPoli poli=new BPJSCekReferensiPoli(null,false);
    private String URL="",requestJson,user="",link="",utc="";
    private HttpHeaders headers;
    private HttpEntity requestEntity;
    private ObjectMapper mapper = new ObjectMapper();
    private JsonNode root;
    private JsonNode nameNode;
    private JsonNode response;
    private RujukanSatuSehatVClaim rujukanss=new RujukanSatuSehatVClaim();
    private DlgLogApiRujukan logapi;
    private PanelRujukanSatuSehat panelss;
    private final widget.TabPane TabRujukan=new widget.TabPane();
    /** Creates new form DlgRujuk
     * @param parent
     * @param modal */
    public BPJSRujukanKeluarSatuSehat(java.awt.Frame parent, boolean modal) {
        super(parent, modal);
        initComponents();
        pasangMenuSuratLengkap();
        this.setLocation(8,1);
        setSize(628,674);


        Object[] row={
            "No.SEP","No.Rawat","No.RM","Nama Pasien","Tgl.Rujukan", 
            "No.Rujukan","Kode PPK","Nama PPK Rujukan","Jenis Pelayanan","Tipe Rujukan","Catatan",
            "Kode Diagnosa","Nama Diagnosa", "Kode Poli", "Nama Poli","R.Kunjungan","No.Rujukan SatuSehat"
        };
        tabMode=new DefaultTableModel(null,row){
              @Override public boolean isCellEditable(int rowIndex, int colIndex){return false;}
        };
        tbObat.setModel(tabMode);

        //tbObat.setDefaultRenderer(Object.class, new WarnaTable(panelJudul.getBackground(),tbObat.getBackground()));
        tbObat.setPreferredScrollableViewportSize(new Dimension(500,500));
        tbObat.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);

        for (i = 0; i < 17; i++) {
            TableColumn column = tbObat.getColumnModel().getColumn(i);
            if(i==0){
                column.setPreferredWidth(120);
            }else if(i==1){
                column.setPreferredWidth(110);
            }else if(i==2){
                column.setPreferredWidth(70);
            }else if(i==3){
                column.setPreferredWidth(180);
            }else if(i==4){
                column.setPreferredWidth(70);
            }else if(i==5){
                column.setPreferredWidth(120);
            }else if(i==6){
                column.setPreferredWidth(70);
            }else if(i==7){
                column.setPreferredWidth(180);
            }else if(i==8){
                column.setPreferredWidth(130);
            }else if(i==9){
                column.setPreferredWidth(130);
            }else if(i==10){
                column.setPreferredWidth(150);
            }else if(i==11){
                column.setPreferredWidth(100);
            }else if(i==12){
                column.setPreferredWidth(180);
            }else if(i==13){
                column.setPreferredWidth(80);
            }else if(i==14){
                column.setPreferredWidth(150);
            }else if(i==15){
                column.setPreferredWidth(70);
            }else if(i==16){
                column.setPreferredWidth(130);
            }
        }
        tbObat.setDefaultRenderer(Object.class, new WarnaTable());

        TCari.setDocument(new batasInput((byte)100).getKata(TCari));
        if(koneksiDB.CARICEPAT().equals("aktif")){
            TCari.getDocument().addDocumentListener(new javax.swing.event.DocumentListener(){
                @Override
                public void insertUpdate(DocumentEvent e) {
                    if(TCari.getText().length()>2){
                        tampil();
                    }
                }
                @Override
                public void removeUpdate(DocumentEvent e) {
                    if(TCari.getText().length()>2){
                        tampil();
                    }
                }
                @Override
                public void changedUpdate(DocumentEvent e) {
                    if(TCari.getText().length()>2){
                        tampil();
                    }
                }
            });
        }
        
        faskes.addWindowListener(new WindowListener() {
            @Override
            public void windowOpened(WindowEvent e) {}
            @Override
            public void windowClosing(WindowEvent e) {}
            @Override
            public void windowClosed(WindowEvent e) {
                if(faskes.getTable().getSelectedRow()!= -1){  
                    KdPpkRujukan1.setText(faskes.getTable().getValueAt(faskes.getTable().getSelectedRow(),1).toString());
                    NmPpkRujukan1.setText(faskes.getTable().getValueAt(faskes.getTable().getSelectedRow(),2).toString());
                    KdPpkRujukan1.requestFocus();
                }                      
            }
            @Override
            public void windowIconified(WindowEvent e) {}
            @Override
            public void windowDeiconified(WindowEvent e) {}
            @Override
            public void windowActivated(WindowEvent e) {}
            @Override
            public void windowDeactivated(WindowEvent e) {}
        });
        
        faskes.getTable().addKeyListener(new KeyListener() {
            @Override
            public void keyTyped(KeyEvent e) {}
            @Override
            public void keyPressed(KeyEvent e) {
                if(e.getKeyCode()==KeyEvent.VK_SPACE){
                    faskes.dispose();
                }
            }
            @Override
            public void keyReleased(KeyEvent e) {}
        });  
        
        penyakit.addWindowListener(new WindowListener() {
            @Override
            public void windowOpened(WindowEvent e) {}
            @Override
            public void windowClosing(WindowEvent e) {}
            @Override
            public void windowClosed(WindowEvent e) {
                if(penyakit.getTable().getSelectedRow()!= -1){   
                    KdPenyakit1.setText(penyakit.getTable().getValueAt(penyakit.getTable().getSelectedRow(),1).toString());
                    NmPenyakit1.setText(penyakit.getTable().getValueAt(penyakit.getTable().getSelectedRow(),2).toString());
                    KdPenyakit1.requestFocus();
                }                      
            }
            @Override
            public void windowIconified(WindowEvent e) {}
            @Override
            public void windowDeiconified(WindowEvent e) {}
            @Override
            public void windowActivated(WindowEvent e) {}
            @Override
            public void windowDeactivated(WindowEvent e) {}
        });
        
        penyakit.getTable().addKeyListener(new KeyListener() {
            @Override
            public void keyTyped(KeyEvent e) {}
            @Override
            public void keyPressed(KeyEvent e) {
                if(e.getKeyCode()==KeyEvent.VK_SPACE){
                    penyakit.dispose();
                }
            }
            @Override
            public void keyReleased(KeyEvent e) {}
        });  
        
        poli.addWindowListener(new WindowListener() {
            @Override
            public void windowOpened(WindowEvent e) {}
            @Override
            public void windowClosing(WindowEvent e) {}
            @Override
            public void windowClosed(WindowEvent e) {
                if(poli.getTable().getSelectedRow()!= -1){  
                    KdPoli1.setText(poli.getTable().getValueAt(poli.getTable().getSelectedRow(),1).toString());
                    NmPoli1.setText(poli.getTable().getValueAt(poli.getTable().getSelectedRow(),2).toString());
                    KdPoli1.requestFocus();
                }  
            }
            @Override
            public void windowIconified(WindowEvent e) {}
            @Override
            public void windowDeiconified(WindowEvent e) {}
            @Override
            public void windowActivated(WindowEvent e) {}
            @Override
            public void windowDeactivated(WindowEvent e) {}
        });
        
        poli.getTable().addKeyListener(new KeyListener() {
            @Override
            public void keyTyped(KeyEvent e) {}
            @Override
            public void keyPressed(KeyEvent e) {
                if(e.getKeyCode()==KeyEvent.VK_SPACE){
                    poli.dispose();
                }
            }
            @Override
            public void keyReleased(KeyEvent e) {}
        }); 
        
        try {
            link=koneksiDB.URLAPIBPJS();
        } catch (Exception e) {
            System.out.println("E : "+e);
        }
        
        try {
            user="RSPW"+akses.getkode().replace(" ","").substring(0,9);
        } catch (Exception e) {
            user="RSPW"+akses.getkode();
        }

        // RSPW: log request/response API (permintaan BPJS saat UAT) di jendela mengambang selalu di atas,
        // aktif bila TAMPILLOGAPIRUJUKAN=yes di setting/database.xml.
        if(RujukanSatuSehatVClaim.isLogApiAktif()){
            logapi=new DlgLogApiRujukan(this);
            rujukanss.setPencatat(logapi);
            addComponentListener(new java.awt.event.ComponentAdapter(){
                @Override
                public void componentShown(java.awt.event.ComponentEvent e){
                    logapi.setVisible(true);
                }
                @Override
                public void componentHidden(java.awt.event.ComponentEvent e){
                    logapi.setVisible(false);
                }
            });
        }

        // RSPW: isian dalam satu runtutan blok tanpa pop-up. Blok 1-2 isian rujukan bawaan form,
        // blok 3-5 Satu Sehat (PanelRujukanSatuSehat). Isian di atas bisa di-scroll, tabel data rujukan di bawah.
        internalFrame6.setBorder(PanelRujukanSatuSehat.judul("::[ 1-2. Pasien, SEP, Diagnosa dan Poli Tujuan ]::"));
        panelss=new PanelRujukanSatuSehat(rujukanss,new PanelRujukanSatuSehat.Isian(){
            @Override
            public String getNoRawat(){
                return TNoRawat.getText();
            }
            @Override
            public String getNoSep(){
                return TNoSep.getText();
            }
            @Override
            public String getKdDiagnosa(){
                return KdPenyakit1.getText();
            }
            @Override
            public String getKdPoli(){
                return KdPoli1.getText();
            }
            @Override
            public String getTglRencana(){
                return Valid.SetTgl(TanggalKunjungRujukan.getSelectedItem()+"");
            }
            @Override
            public void setFaskes(String kdppk,String nmppk){
                KdPpkRujukan1.setText(kdppk);
                NmPpkRujukan1.setText(nmppk);
            }
        });
        // PPK Rujukan baru terisi setelah blok 3-5, jadi dipindah ke baris paling bawah blok 5.
        // Jns.Pelayanan dan R.Kunjungan digeser ke kiri mengisi baris yang ditinggalkan.
        internalFrame6.remove(jLabel12);
        internalFrame6.remove(KdPpkRujukan1);
        internalFrame6.remove(NmPpkRujukan1);
        internalFrame6.remove(btnPPKRujukan1);
        jLabel12.setBounds(0,4,102,23);
        KdPpkRujukan1.setBounds(110,4,75,23);
        NmPpkRujukan1.setBounds(190,4,250,23);
        btnPPKRujukan1.setBounds(442,4,28,23);
        panelss.getPanelPpkRujukan().add(jLabel12);
        panelss.getPanelPpkRujukan().add(KdPpkRujukan1);
        panelss.getPanelPpkRujukan().add(NmPpkRujukan1);
        panelss.getPanelPpkRujukan().add(btnPPKRujukan1);
        jLabel31.setBounds(0,80,102,23);
        JenisPelayanan1.setBounds(110,80,123,23);
        jLabel50.setBounds(240,80,85,23);
        TanggalKunjungRujukan.setBounds(330,80,90,23);
        javax.swing.JPanel isianatas=new javax.swing.JPanel(new java.awt.BorderLayout(1,1));
        isianatas.setOpaque(false);
        isianatas.add(internalFrame6,java.awt.BorderLayout.PAGE_START);
        isianatas.add(panelss,java.awt.BorderLayout.CENTER);
        widget.ScrollPane ScrollIsian=new widget.ScrollPane();
        ScrollIsian.setOpaque(true);
        ScrollIsian.setViewportView(isianatas);
        ScrollIsian.getVerticalScrollBar().setUnitIncrement(16);
        // dua tab: Input Rujukan (blok 1-5) dan Data Rujukan (tabel + pencarian Key Word),
        // tombol Simpan/Ganti/Hapus/Cetak/Keluar tetap di bawah untuk kedua tab
        internalFrame1.remove(internalFrame6);
        internalFrame1.remove(Scroll);
        jPanel3.remove(panelGlass9);
        javax.swing.JPanel PanelData=new javax.swing.JPanel(new java.awt.BorderLayout(1,1));
        PanelData.setOpaque(false);
        PanelData.add(Scroll,java.awt.BorderLayout.CENTER);
        PanelData.add(panelGlass9,java.awt.BorderLayout.PAGE_END);
        TabRujukan.setBackground(new java.awt.Color(255,255,254));
        TabRujukan.setForeground(new java.awt.Color(50,50,50));
        TabRujukan.setFont(new java.awt.Font("Tahoma",0,11));
        TabRujukan.setName("TabRujukan");
        TabRujukan.addTab("Input Rujukan",ScrollIsian);
        TabRujukan.addTab("Data Rujukan",PanelData);
        internalFrame1.add(TabRujukan,java.awt.BorderLayout.CENTER);
        jPanel3.setPreferredSize(new java.awt.Dimension(jPanel3.getPreferredSize().width,panelGlass8.getPreferredSize().height));
        // dobel klik baris data rujukan: data dimuat lalu pindah ke tab Input untuk diubah
        tbObat.addMouseListener(new java.awt.event.MouseAdapter(){
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e){
                if((e.getClickCount()==2)&&(tbObat.getSelectedRow()!=-1)){
                    TabRujukan.setSelectedIndex(0);
                }
            }
        });
        TipeRujukan.addItemListener(evt->panelss.setAktif(isRujukanSatuSehat()));
    }


    /** This method is called from within the constructor to
     * initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is
     * always regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        jPopupMenu1 = new javax.swing.JPopupMenu();
        MnSuratRujukan = new javax.swing.JMenuItem();
        internalFrame1 = new widget.InternalFrame();
        Scroll = new widget.ScrollPane();
        tbObat = new widget.Table();
        jPanel3 = new javax.swing.JPanel();
        panelGlass8 = new widget.panelisi();
        jLabel19 = new widget.Label();
        DTPCari1 = new widget.Tanggal();
        jLabel21 = new widget.Label();
        DTPCari2 = new widget.Tanggal();
        jLabel22 = new widget.Label();
        BtnSimpan = new widget.Button();
        BtnEdit = new widget.Button();
        BtnHapus = new widget.Button();
        BtnPrint = new widget.Button();
        BtnKeluar = new widget.Button();
        panelGlass9 = new widget.panelisi();
        jLabel6 = new widget.Label();
        TCari = new widget.TextBox();
        BtnCari = new widget.Button();
        BtnAll = new widget.Button();
        jLabel7 = new widget.Label();
        LCount = new widget.Label();
        internalFrame6 = new widget.InternalFrame();
        jLabel30 = new widget.Label();
        TanggalRujukKeluar = new widget.Tanggal();
        jLabel12 = new widget.Label();
        KdPpkRujukan1 = new widget.TextBox();
        NmPpkRujukan1 = new widget.TextBox();
        btnPPKRujukan1 = new widget.Button();
        jLabel31 = new widget.Label();
        JenisPelayanan1 = new widget.ComboBox();
        jLabel32 = new widget.Label();
        KdPenyakit1 = new widget.TextBox();
        NmPenyakit1 = new widget.TextBox();
        btnDiagnosa1 = new widget.Button();
        LabelPoli1 = new widget.Label();
        KdPoli1 = new widget.TextBox();
        NmPoli1 = new widget.TextBox();
        btnPoli1 = new widget.Button();
        jLabel33 = new widget.Label();
        TipeRujukan = new widget.ComboBox();
        jLabel34 = new widget.Label();
        Catatan1 = new widget.TextBox();
        jLabel50 = new widget.Label();
        TanggalKunjungRujukan = new widget.Tanggal();
        jLabel35 = new widget.Label();
        TNoRawat = new widget.TextBox();
        jLabel38 = new widget.Label();
        TNoSep = new widget.TextBox();
        jLabel36 = new widget.Label();
        TNama = new widget.TextBox();
        NoRM = new widget.TextBox();

        jPopupMenu1.setName("jPopupMenu1"); // NOI18N

        MnSuratRujukan.setBackground(new java.awt.Color(255, 255, 254));
        MnSuratRujukan.setFont(new java.awt.Font("Tahoma", 0, 11)); // NOI18N
        MnSuratRujukan.setForeground(java.awt.Color.darkGray);
        MnSuratRujukan.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/category.png"))); // NOI18N
        MnSuratRujukan.setText("Surat Rujukan");
        MnSuratRujukan.setName("MnSuratRujukan"); // NOI18N
        MnSuratRujukan.setPreferredSize(new java.awt.Dimension(170, 28));
        MnSuratRujukan.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                MnSuratRujukanActionPerformed(evt);
            }
        });
        jPopupMenu1.add(MnSuratRujukan);

        setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);
        setUndecorated(true);
        setResizable(false);

        internalFrame1.setBorder(javax.swing.BorderFactory.createTitledBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(240, 245, 235)), "::[ Data Rujukan Keluar VClaim Satu Sehat ]::", javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION, javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Tahoma", 0, 11), new java.awt.Color(50, 50, 50))); // NOI18N
        internalFrame1.setFont(new java.awt.Font("Tahoma", 2, 12)); // NOI18N
        internalFrame1.setName("internalFrame1"); // NOI18N
        internalFrame1.setLayout(new java.awt.BorderLayout(1, 1));

        Scroll.setName("Scroll"); // NOI18N
        Scroll.setOpaque(true);
        Scroll.setPreferredSize(new java.awt.Dimension(452, 200));

        tbObat.setAutoCreateRowSorter(true);
        tbObat.setToolTipText("Silahkan klik untuk memilih data yang mau diedit ataupun dihapus");
        tbObat.setComponentPopupMenu(jPopupMenu1);
        tbObat.setName("tbObat"); // NOI18N
        tbObat.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                tbObatMouseClicked(evt);
            }
        });
        tbObat.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyReleased(java.awt.event.KeyEvent evt) {
                tbObatKeyReleased(evt);
            }
        });
        Scroll.setViewportView(tbObat);

        internalFrame1.add(Scroll, java.awt.BorderLayout.CENTER);

        jPanel3.setName("jPanel3"); // NOI18N
        jPanel3.setOpaque(false);
        jPanel3.setPreferredSize(new java.awt.Dimension(44, 100));
        jPanel3.setLayout(new java.awt.BorderLayout(1, 1));

        panelGlass8.setName("panelGlass8"); // NOI18N
        panelGlass8.setPreferredSize(new java.awt.Dimension(44, 44));
        panelGlass8.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 5, 9));

        jLabel19.setText("Tgl.Rujuk :");
        jLabel19.setName("jLabel19"); // NOI18N
        jLabel19.setPreferredSize(new java.awt.Dimension(67, 23));
        panelGlass8.add(jLabel19);

        DTPCari1.setForeground(new java.awt.Color(50, 70, 50));
        DTPCari1.setModel(new javax.swing.DefaultComboBoxModel(new String[] { "12-11-2026" }));
        DTPCari1.setDisplayFormat("dd-MM-yyyy");
        DTPCari1.setName("DTPCari1"); // NOI18N
        DTPCari1.setOpaque(false);
        DTPCari1.setPreferredSize(new java.awt.Dimension(95, 23));
        panelGlass8.add(DTPCari1);

        jLabel21.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        jLabel21.setText("s.d.");
        jLabel21.setName("jLabel21"); // NOI18N
        jLabel21.setPreferredSize(new java.awt.Dimension(23, 23));
        panelGlass8.add(jLabel21);

        DTPCari2.setForeground(new java.awt.Color(50, 70, 50));
        DTPCari2.setModel(new javax.swing.DefaultComboBoxModel(new String[] { "12-11-2026" }));
        DTPCari2.setDisplayFormat("dd-MM-yyyy");
        DTPCari2.setName("DTPCari2"); // NOI18N
        DTPCari2.setOpaque(false);
        DTPCari2.setPreferredSize(new java.awt.Dimension(95, 23));
        panelGlass8.add(DTPCari2);

        jLabel22.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        jLabel22.setName("jLabel22"); // NOI18N
        jLabel22.setPreferredSize(new java.awt.Dimension(73, 23));
        panelGlass8.add(jLabel22);

        BtnSimpan.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/save-16x16.png"))); // NOI18N
        BtnSimpan.setMnemonic('H');
        BtnSimpan.setText("Simpan");
        BtnSimpan.setToolTipText("Alt+H");
        BtnSimpan.setName("BtnSimpan"); // NOI18N
        BtnSimpan.setPreferredSize(new java.awt.Dimension(100, 30));
        BtnSimpan.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnSimpanActionPerformed(evt);
            }
        });
        BtnSimpan.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                BtnSimpanKeyPressed(evt);
            }
        });
        panelGlass8.add(BtnSimpan);

        BtnEdit.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/inventaris.png"))); // NOI18N
        BtnEdit.setMnemonic('G');
        BtnEdit.setText("Ganti");
        BtnEdit.setToolTipText("Alt+G");
        BtnEdit.setName("BtnEdit"); // NOI18N
        BtnEdit.setPreferredSize(new java.awt.Dimension(100, 30));
        BtnEdit.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnEditActionPerformed(evt);
            }
        });
        BtnEdit.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                BtnEditKeyPressed(evt);
            }
        });
        panelGlass8.add(BtnEdit);

        BtnHapus.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/stop_f2.png"))); // NOI18N
        BtnHapus.setMnemonic('H');
        BtnHapus.setText("Hapus");
        BtnHapus.setToolTipText("Alt+H");
        BtnHapus.setName("BtnHapus"); // NOI18N
        BtnHapus.setPreferredSize(new java.awt.Dimension(100, 30));
        BtnHapus.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnHapusActionPerformed(evt);
            }
        });
        BtnHapus.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                BtnHapusKeyPressed(evt);
            }
        });
        panelGlass8.add(BtnHapus);

        BtnPrint.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/b_print.png"))); // NOI18N
        BtnPrint.setMnemonic('T');
        BtnPrint.setText("Cetak");
        BtnPrint.setToolTipText("Alt+T");
        BtnPrint.setName("BtnPrint"); // NOI18N
        BtnPrint.setPreferredSize(new java.awt.Dimension(100, 30));
        BtnPrint.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnPrintActionPerformed(evt);
            }
        });
        BtnPrint.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                BtnPrintKeyPressed(evt);
            }
        });
        panelGlass8.add(BtnPrint);

        BtnKeluar.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/exit.png"))); // NOI18N
        BtnKeluar.setMnemonic('K');
        BtnKeluar.setText("Keluar");
        BtnKeluar.setToolTipText("Alt+K");
        BtnKeluar.setName("BtnKeluar"); // NOI18N
        BtnKeluar.setPreferredSize(new java.awt.Dimension(100, 30));
        BtnKeluar.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnKeluarActionPerformed(evt);
            }
        });
        BtnKeluar.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                BtnKeluarKeyPressed(evt);
            }
        });
        panelGlass8.add(BtnKeluar);

        jPanel3.add(panelGlass8, java.awt.BorderLayout.CENTER);

        panelGlass9.setName("panelGlass9"); // NOI18N
        panelGlass9.setPreferredSize(new java.awt.Dimension(44, 44));
        panelGlass9.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 5, 9));

        jLabel6.setText("Key Word :");
        jLabel6.setName("jLabel6"); // NOI18N
        jLabel6.setPreferredSize(new java.awt.Dimension(70, 23));
        panelGlass9.add(jLabel6);

        TCari.setName("TCari"); // NOI18N
        TCari.setPreferredSize(new java.awt.Dimension(470, 23));
        TCari.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                TCariKeyPressed(evt);
            }
        });
        panelGlass9.add(TCari);

        BtnCari.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/accept.png"))); // NOI18N
        BtnCari.setMnemonic('3');
        BtnCari.setToolTipText("Alt+3");
        BtnCari.setName("BtnCari"); // NOI18N
        BtnCari.setPreferredSize(new java.awt.Dimension(28, 23));
        BtnCari.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnCariActionPerformed(evt);
            }
        });
        BtnCari.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                BtnCariKeyPressed(evt);
            }
        });
        panelGlass9.add(BtnCari);

        BtnAll.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/Search-16x16.png"))); // NOI18N
        BtnAll.setMnemonic('M');
        BtnAll.setToolTipText("Alt+M");
        BtnAll.setName("BtnAll"); // NOI18N
        BtnAll.setPreferredSize(new java.awt.Dimension(28, 23));
        BtnAll.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnAllActionPerformed(evt);
            }
        });
        BtnAll.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                BtnAllKeyPressed(evt);
            }
        });
        panelGlass9.add(BtnAll);

        jLabel7.setText("Record :");
        jLabel7.setName("jLabel7"); // NOI18N
        jLabel7.setPreferredSize(new java.awt.Dimension(65, 23));
        panelGlass9.add(jLabel7);

        LCount.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        LCount.setText("0");
        LCount.setName("LCount"); // NOI18N
        LCount.setPreferredSize(new java.awt.Dimension(50, 23));
        panelGlass9.add(LCount);

        jPanel3.add(panelGlass9, java.awt.BorderLayout.PAGE_START);

        internalFrame1.add(jPanel3, java.awt.BorderLayout.PAGE_END);

        internalFrame6.setName("internalFrame6"); // NOI18N
        internalFrame6.setPreferredSize(new java.awt.Dimension(0, 153));
        internalFrame6.setLayout(null);

        jLabel30.setText("Tanggal Rujukan :");
        jLabel30.setName("jLabel30"); // NOI18N
        internalFrame6.add(jLabel30);
        jLabel30.setBounds(0, 50, 102, 23);

        TanggalRujukKeluar.setEditable(false);
        TanggalRujukKeluar.setForeground(new java.awt.Color(50, 70, 50));
        TanggalRujukKeluar.setModel(new javax.swing.DefaultComboBoxModel(new String[] { "12-11-2026" }));
        TanggalRujukKeluar.setDisplayFormat("dd-MM-yyyy");
        TanggalRujukKeluar.setName("TanggalRujukKeluar"); // NOI18N
        TanggalRujukKeluar.setOpaque(false);
        TanggalRujukKeluar.setPreferredSize(new java.awt.Dimension(95, 23));
        internalFrame6.add(TanggalRujukKeluar);
        TanggalRujukKeluar.setBounds(110, 50, 90, 23);

        jLabel12.setText("PPK Rujukan :");
        jLabel12.setName("jLabel12"); // NOI18N
        internalFrame6.add(jLabel12);
        jLabel12.setBounds(0, 80, 102, 23);

        KdPpkRujukan1.setEditable(false);
        KdPpkRujukan1.setBackground(new java.awt.Color(245, 250, 240));
        KdPpkRujukan1.setHighlighter(null);
        KdPpkRujukan1.setName("KdPpkRujukan1"); // NOI18N
        internalFrame6.add(KdPpkRujukan1);
        KdPpkRujukan1.setBounds(110, 80, 75, 23);

        NmPpkRujukan1.setEditable(false);
        NmPpkRujukan1.setBackground(new java.awt.Color(245, 250, 240));
        NmPpkRujukan1.setHighlighter(null);
        NmPpkRujukan1.setName("NmPpkRujukan1"); // NOI18N
        internalFrame6.add(NmPpkRujukan1);
        NmPpkRujukan1.setBounds(190, 80, 200, 23);

        btnPPKRujukan1.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/190.png"))); // NOI18N
        btnPPKRujukan1.setMnemonic('X');
        btnPPKRujukan1.setToolTipText("Alt+X");
        btnPPKRujukan1.setName("btnPPKRujukan1"); // NOI18N
        btnPPKRujukan1.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnPPKRujukan1ActionPerformed(evt);
            }
        });
        btnPPKRujukan1.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                btnPPKRujukan1KeyPressed(evt);
            }
        });
        internalFrame6.add(btnPPKRujukan1);
        btnPPKRujukan1.setBounds(390, 80, 28, 23);

        jLabel31.setText("Jns.Pelayanan :");
        jLabel31.setName("jLabel31"); // NOI18N
        internalFrame6.add(jLabel31);
        jLabel31.setBounds(430, 80, 85, 23);

        JenisPelayanan1.setModel(new javax.swing.DefaultComboBoxModel(new String[] { "1. Rawat Inap", "2. Rawat Jalan" }));
        JenisPelayanan1.setSelectedIndex(1);
        JenisPelayanan1.setName("JenisPelayanan1"); // NOI18N
        JenisPelayanan1.addItemListener(new java.awt.event.ItemListener() {
            public void itemStateChanged(java.awt.event.ItemEvent evt) {
                JenisPelayanan1ItemStateChanged(evt);
            }
        });
        JenisPelayanan1.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                JenisPelayanan1ActionPerformed(evt);
            }
        });
        JenisPelayanan1.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                JenisPelayanan1KeyPressed(evt);
            }
        });
        internalFrame6.add(JenisPelayanan1);
        JenisPelayanan1.setBounds(520, 80, 123, 23);

        jLabel32.setText("Diagnosa Rujuk :");
        jLabel32.setName("jLabel32"); // NOI18N
        internalFrame6.add(jLabel32);
        jLabel32.setBounds(0, 110, 102, 23);

        KdPenyakit1.setEditable(false);
        KdPenyakit1.setBackground(new java.awt.Color(245, 250, 240));
        KdPenyakit1.setHighlighter(null);
        KdPenyakit1.setName("KdPenyakit1"); // NOI18N
        internalFrame6.add(KdPenyakit1);
        KdPenyakit1.setBounds(110, 110, 75, 23);

        NmPenyakit1.setEditable(false);
        NmPenyakit1.setBackground(new java.awt.Color(245, 250, 240));
        NmPenyakit1.setHighlighter(null);
        NmPenyakit1.setName("NmPenyakit1"); // NOI18N
        internalFrame6.add(NmPenyakit1);
        NmPenyakit1.setBounds(190, 110, 200, 23);

        btnDiagnosa1.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/190.png"))); // NOI18N
        btnDiagnosa1.setMnemonic('X');
        btnDiagnosa1.setToolTipText("Alt+X");
        btnDiagnosa1.setName("btnDiagnosa1"); // NOI18N
        btnDiagnosa1.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnDiagnosa1ActionPerformed(evt);
            }
        });
        btnDiagnosa1.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                btnDiagnosa1KeyPressed(evt);
            }
        });
        internalFrame6.add(btnDiagnosa1);
        btnDiagnosa1.setBounds(390, 110, 28, 23);

        LabelPoli1.setText("Poli Tujuan :");
        LabelPoli1.setName("LabelPoli1"); // NOI18N
        internalFrame6.add(LabelPoli1);
        LabelPoli1.setBounds(430, 110, 85, 23);

        KdPoli1.setEditable(false);
        KdPoli1.setBackground(new java.awt.Color(245, 250, 240));
        KdPoli1.setHighlighter(null);
        KdPoli1.setName("KdPoli1"); // NOI18N
        internalFrame6.add(KdPoli1);
        KdPoli1.setBounds(520, 110, 65, 23);

        NmPoli1.setEditable(false);
        NmPoli1.setBackground(new java.awt.Color(245, 250, 240));
        NmPoli1.setHighlighter(null);
        NmPoli1.setName("NmPoli1"); // NOI18N
        internalFrame6.add(NmPoli1);
        NmPoli1.setBounds(590, 110, 200, 23);

        btnPoli1.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/190.png"))); // NOI18N
        btnPoli1.setMnemonic('X');
        btnPoli1.setToolTipText("Alt+X");
        btnPoli1.setName("btnPoli1"); // NOI18N
        btnPoli1.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnPoli1ActionPerformed(evt);
            }
        });
        btnPoli1.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                btnPoli1KeyPressed(evt);
            }
        });
        internalFrame6.add(btnPoli1);
        btnPoli1.setBounds(790, 110, 28, 23);

        jLabel33.setText("Tipe Rujukan :");
        jLabel33.setName("jLabel33"); // NOI18N
        internalFrame6.add(jLabel33);
        jLabel33.setBounds(200, 50, 80, 23);

        TipeRujukan.setModel(new javax.swing.DefaultComboBoxModel(new String[] { "0. Penuh", "1. Partial", "2. Rujuk Balik" }));
        TipeRujukan.setName("TipeRujukan"); // NOI18N
        TipeRujukan.addItemListener(new java.awt.event.ItemListener() {
            public void itemStateChanged(java.awt.event.ItemEvent evt) {
                TipeRujukanItemStateChanged(evt);
            }
        });
        TipeRujukan.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                TipeRujukanActionPerformed(evt);
            }
        });
        TipeRujukan.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                TipeRujukanKeyPressed(evt);
            }
        });
        internalFrame6.add(TipeRujukan);
        TipeRujukan.setBounds(290, 50, 130, 23);

        jLabel34.setText("Catatan :");
        jLabel34.setName("jLabel34"); // NOI18N
        internalFrame6.add(jLabel34);
        jLabel34.setBounds(430, 50, 85, 23);

        Catatan1.setHighlighter(null);
        Catatan1.setName("Catatan1"); // NOI18N
        Catatan1.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                Catatan1KeyPressed(evt);
            }
        });
        internalFrame6.add(Catatan1);
        Catatan1.setBounds(520, 50, 298, 23);

        jLabel50.setText("R.Kunjungan :");
        jLabel50.setName("jLabel50"); // NOI18N
        internalFrame6.add(jLabel50);
        jLabel50.setBounds(640, 80, 80, 23);

        TanggalKunjungRujukan.setForeground(new java.awt.Color(50, 70, 50));
        TanggalKunjungRujukan.setModel(new javax.swing.DefaultComboBoxModel(new String[] { "12-11-2026" }));
        TanggalKunjungRujukan.setDisplayFormat("dd-MM-yyyy");
        TanggalKunjungRujukan.setName("TanggalKunjungRujukan"); // NOI18N
        TanggalKunjungRujukan.setOpaque(false);
        TanggalKunjungRujukan.setPreferredSize(new java.awt.Dimension(95, 23));
        internalFrame6.add(TanggalKunjungRujukan);
        TanggalKunjungRujukan.setBounds(720, 80, 90, 23);

        jLabel35.setText("No. Rawat :");
        jLabel35.setName("jLabel35"); // NOI18N
        internalFrame6.add(jLabel35);
        jLabel35.setBounds(380, 20, 90, 23);

        TNoRawat.setEditable(false);
        TNoRawat.setHighlighter(null);
        TNoRawat.setName("TNoRawat"); // NOI18N
        internalFrame6.add(TNoRawat);
        TNoRawat.setBounds(480, 20, 140, 23);

        jLabel38.setText("No. SEP :");
        jLabel38.setName("jLabel38"); // NOI18N
        internalFrame6.add(jLabel38);
        jLabel38.setBounds(620, 20, 50, 23);

        TNoSep.setEditable(false);
        TNoSep.setHighlighter(null);
        TNoSep.setName("TNoSep"); // NOI18N
        internalFrame6.add(TNoSep);
        TNoSep.setBounds(680, 20, 140, 23);

        jLabel36.setText("Nama :");
        jLabel36.setName("jLabel36"); // NOI18N
        internalFrame6.add(jLabel36);
        jLabel36.setBounds(30, 20, 70, 23);

        TNama.setEditable(false);
        TNama.setHighlighter(null);
        TNama.setName("TNama"); // NOI18N
        internalFrame6.add(TNama);
        TNama.setBounds(190, 20, 210, 23);

        NoRM.setEditable(false);
        NoRM.setHighlighter(null);
        NoRM.setName("NoRM"); // NOI18N
        internalFrame6.add(NoRM);
        NoRM.setBounds(110, 20, 70, 23);

        internalFrame1.add(internalFrame6, java.awt.BorderLayout.PAGE_START);


        getContentPane().add(internalFrame1, java.awt.BorderLayout.CENTER);

        pack();
    }// </editor-fold>//GEN-END:initComponents

    private void BtnHapusActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnHapusActionPerformed
        if(tbObat.getSelectedRow()!= -1){
            try {
                bodyWithDeleteRequest();
            }catch (Exception ex) {
                System.out.println("Notifikasi Bridging : "+ex);
                if(ex.toString().contains("UnknownHostException")){
                    JOptionPane.showMessageDialog(null,"Koneksi ke server BPJS terputus...!");
                }
            }
        }else{
            JOptionPane.showMessageDialog(null,"Silahkan pilih dulu data yang mau dihapus..!!");
        }  
}//GEN-LAST:event_BtnHapusActionPerformed

    private void BtnHapusKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_BtnHapusKeyPressed
        if(evt.getKeyCode()==KeyEvent.VK_SPACE){
            BtnHapusActionPerformed(null);
        }else{
            //Valid.pindah(evt, BtnBatal, BtnEdit);
        }
}//GEN-LAST:event_BtnHapusKeyPressed

    private void BtnEditActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnEditActionPerformed
        if(tbObat.getSelectedRow()!= -1){
            if (KdPpkRujukan1.getText().trim().equals("")||NmPpkRujukan1.getText().trim().equals("")) {
                Valid.textKosong(KdPpkRujukan1, "PPK Rujukan");
            }else if (KdPenyakit1.getText().trim().equals("")||NmPenyakit1.getText().trim().equals("")) {
                Valid.textKosong(KdPenyakit1, "Diagnosa");
            }else if (Catatan1.getText().trim().equals("")) {
                Valid.textKosong(Catatan1, "Catatan");
            }else if(KdPoli1.getText().trim().equals("")||NmPoli1.getText().trim().equals("")){
                Valid.textKosong(KdPoli1, "Poli Tujuan");        
            }else{  
                // RSPW: tipe Penuh diubah lewat PUT /Rujukan/Update vclaim-sisrute-rest (blok satuSehatRujukan),
                // kriteria dan faskes tujuan dipilih ulang di blok 3-5. Tipe lain tetap /Rujukan/2.0/Update.
                boolean satusehat=isRujukanSatuSehat();
                if(satusehat&&!rujukanss.siapSimpan(TNoRawat.getText(),KdPpkRujukan1.getText(),KdPenyakit1.getText())){
                    JOptionPane.showMessageDialog(null,rujukanss.getPesan()+"\nUntuk mengubah rujukan Satu Sehat, isi ulang blok 3-5 (Cek Data, Ambil Kriteria, Cari Faskes).");
                    return;
                }
                String norujukan=tbObat.getValueAt(tbObat.getSelectedRow(),5).toString();
                try {
                    rujukanss.setKeterangan("Rujukan ke "+NmPpkRujukan1.getText(),Catatan1.getText());
                    URL = satusehat?rujukanss.getLink()+RujukanSatuSehatVClaim.URL_UPDATE:link+"/Rujukan/2.0/Update";
                    headers = new HttpHeaders();
                    headers.setContentType(satusehat?MediaType.APPLICATION_JSON:MediaType.APPLICATION_FORM_URLENCODED);
                    headers.add("X-Cons-ID",koneksiDB.CONSIDAPIBPJS());
                    utc=String.valueOf(api.GetUTCdatetimeAsString());
                    headers.add("X-Timestamp",utc);
                    headers.add("X-Signature",api.getHmac(utc));
                    headers.add("user_key",koneksiDB.USERKEYAPIBPJS());
                    requestJson ="{" +
                                    "\"request\": {" +
                                        "\"t_rujukan\": {" +
                                            "\"noRujukan\": \""+norujukan+"\"," +
                                            (satusehat?"\"noSep\": \""+TNoSep.getText()+"\",":"") +
                                            "\"tglRujukan\": \""+Valid.SetTgl(TanggalRujukKeluar.getSelectedItem()+"")+"\"," +
                                            "\"tglRencanaKunjungan\": \""+Valid.SetTgl(TanggalKunjungRujukan.getSelectedItem()+"")+"\"," +
                                            "\"ppkDirujuk\": \""+KdPpkRujukan1.getText()+"\"," +
                                            "\"jnsPelayanan\": \""+JenisPelayanan1.getSelectedItem().toString().substring(0,1)+"\"," +
                                            "\"catatan\": \""+Catatan1.getText()+"\"," +
                                            "\"diagRujukan\": \""+KdPenyakit1.getText()+"\"," +
                                            "\"tipeRujukan\": \""+TipeRujukan.getSelectedItem().toString().substring(0,1)+"\"," +
                                            "\"poliRujukan\": \""+KdPoli1.getText()+"\"," +
                                            "\"user\": \""+user+"\"" +
                                            (satusehat?",\"satuSehatRujukan\": "+rujukanss.jsonUpdate():"") +
                                        "}" +
                                    "}" +
                                  "}";
                    requestEntity = new HttpEntity(requestJson,headers);
                    String hasil=satusehat
                            ?RujukanSatuSehatVClaim.teks(api.getRest().exchange(URL, HttpMethod.PUT, requestEntity, byte[].class).getBody())
                            :api.getRest().exchange(URL, HttpMethod.PUT, requestEntity, String.class).getBody();
                    rujukanss.catatBpjs("Update Rujukan","PUT",URL,requestJson,hasil,utc);
                    root = mapper.readTree(hasil);
                    nameNode = root.path("metaData");
                    System.out.println("code : "+nameNode.path("code").asText());
                    System.out.println("message : "+nameNode.path("message").asText());
                    if(nameNode.path("code").asText().equals("200")){
                        response = rujukanss.bacaResponse(root,utc);
                        Sequel.mengedit3("bridging_rujukan_bpjs","no_rujukan=?","ppkDirujuk=?,tipeRujukan=?,jnsPelayanan=?,catatan=?,diagRujukan=?,poliRujukan=?,nm_ppkDirujuk=?,nama_diagRujukan=?,nama_poliRujukan=?,tglRencanaKunjungan=?",11,new String[]{
                            KdPpkRujukan1.getText(),TipeRujukan.getSelectedItem().toString(),JenisPelayanan1.getSelectedItem().toString().substring(0,1),Catatan1.getText(),KdPenyakit1.getText(),KdPoli1.getText(),NmPpkRujukan1.getText(),
                            NmPenyakit1.getText(),NmPoli1.getText(),Valid.SetTgl(TanggalKunjungRujukan.getSelectedItem()+""),norujukan
                        });
                        Sequel.mengedit3("rujuk","no_rujuk=?","rujuk_ke=?,keterangan_diagnosa=?,keterangan=?",4,new String[]{
                            NmPpkRujukan1.getText(),NmPenyakit1.getText(),Catatan1.getText(),norujukan
                        });
                        if(satusehat){
                            rujukanss.simpanUpdate(norujukan,response.path("rujukan"));
                            JOptionPane.showMessageDialog(null,"Rujukan "+norujukan+" berhasil diubah\n\n"+
                                    "No. Rujukan Satu Sehat : "+response.path("rujukan").path("noRujukanSatuSehat").asText()+"\n"+
                                    "ServiceRequest ID : "+response.path("rujukan").path("serviceRequestId").asText());
                        }
                        tampil();
                        emptTeks();
                        TabRujukan.setSelectedIndex(1);
                    }else{
                        JOptionPane.showMessageDialog(null,satusehat?RujukanSatuSehatVClaim.rapikanPesan(nameNode.path("message").asText()):nameNode.path("message").asText());
                    }
                }catch (Exception ex) {
                    System.out.println("Notifikasi Bridging : "+ex);
                    rujukanss.catatError("Update Rujukan","PUT",URL,requestJson,ex);
                    if(ex.toString().contains("UnknownHostException")){
                        JOptionPane.showMessageDialog(null,"Koneksi ke server BPJS terputus...!");
                    }else if(isRujukanSatuSehat()){
                        JOptionPane.showMessageDialog(null,RujukanSatuSehatVClaim.pesanError(ex));
                    }
                }
            }
        }     
}//GEN-LAST:event_BtnEditActionPerformed

    private void BtnEditKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_BtnEditKeyPressed
        if(evt.getKeyCode()==KeyEvent.VK_SPACE){
            BtnEditActionPerformed(null);
        }else{
            Valid.pindah(evt, BtnHapus, BtnPrint);
        }
}//GEN-LAST:event_BtnEditKeyPressed

    private void BtnKeluarActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnKeluarActionPerformed
        dispose();
}//GEN-LAST:event_BtnKeluarActionPerformed

    private void BtnKeluarKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_BtnKeluarKeyPressed
        if(evt.getKeyCode()==KeyEvent.VK_SPACE){
            dispose();
        }else{Valid.pindah(evt,BtnEdit,TCari);}
}//GEN-LAST:event_BtnKeluarKeyPressed

    private void BtnPrintActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnPrintActionPerformed
        this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        BtnCariActionPerformed(evt);
        if(tabMode.getRowCount()==0){
            JOptionPane.showMessageDialog(null,"Maaf, data sudah habis. Tidak ada data yang bisa anda print...!!!!");
            TCari.requestFocus();
        }else if(tabMode.getRowCount()!=0){            
            Map<String, Object> param = new HashMap<>(); 
                param.put("namars",akses.getnamars());
                param.put("alamatrs",akses.getalamatrs());
                param.put("kotars",akses.getkabupatenrs());
                param.put("propinsirs",akses.getpropinsirs());
                param.put("kontakrs",akses.getkontakrs());
                param.put("emailrs",akses.getemailrs());   
                param.put("logo",Sequel.cariGambar("select setting.logo from setting")); 
                param.put("tanggal1",Valid.SetTgl(DTPCari1.getSelectedItem()+"")); 
                param.put("tanggal2",Valid.SetTgl(DTPCari2.getSelectedItem()+"")); 
                param.put("parameter","%"+TCari.getText().trim()+"%"); 
            Valid.MyReport("rptBridgingDaftarRujukan.jasper","report","::[ Data Bridging Rujukan VClaim ]::",param);
        }
        this.setCursor(Cursor.getDefaultCursor());
}//GEN-LAST:event_BtnPrintActionPerformed

    private void BtnPrintKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_BtnPrintKeyPressed
        if(evt.getKeyCode()==KeyEvent.VK_SPACE){
            BtnPrintActionPerformed(null);
        }else{
            Valid.pindah(evt, BtnEdit, BtnKeluar);
        }
}//GEN-LAST:event_BtnPrintKeyPressed

    private void TCariKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_TCariKeyPressed
        if(evt.getKeyCode()==KeyEvent.VK_ENTER){
            BtnCariActionPerformed(null);
        }else if(evt.getKeyCode()==KeyEvent.VK_PAGE_DOWN){
            BtnCari.requestFocus();
        }else if(evt.getKeyCode()==KeyEvent.VK_PAGE_UP){
            BtnKeluar.requestFocus();
        }
}//GEN-LAST:event_TCariKeyPressed

    private void BtnCariActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnCariActionPerformed
        tampil();
}//GEN-LAST:event_BtnCariActionPerformed

    private void BtnCariKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_BtnCariKeyPressed
        if(evt.getKeyCode()==KeyEvent.VK_SPACE){
            BtnCariActionPerformed(null);
        }else{
            Valid.pindah(evt, TCari, BtnAll);
        }
}//GEN-LAST:event_BtnCariKeyPressed

    private void BtnAllActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnAllActionPerformed
        TCari.setText("");
        tampil();
}//GEN-LAST:event_BtnAllActionPerformed

    private void BtnAllKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_BtnAllKeyPressed
        if(evt.getKeyCode()==KeyEvent.VK_SPACE){
            tampil();
            TCari.setText("");
        }else{
            //Valid.pindah(evt, BtnCari, TPasien);
        }
}//GEN-LAST:event_BtnAllKeyPressed

    private void tbObatMouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_tbObatMouseClicked
        if(tabMode.getRowCount()!=0){
            try {
                getData();
            } catch (java.lang.NullPointerException e) {
            }
        }
}//GEN-LAST:event_tbObatMouseClicked

    /** Menu klik kanan kedua : surat pengantar + data medis sesuai contoh format RBKP. */
    private void pasangMenuSuratLengkap(){
        javax.swing.JMenuItem menu=new javax.swing.JMenuItem("Surat Rujukan Lengkap");
        menu.setName("MnSuratRujukanLengkap");
        menu.setBackground(new java.awt.Color(255,255,254));
        menu.setFont(new java.awt.Font("Tahoma",0,11));
        menu.setForeground(java.awt.Color.darkGray);
        menu.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/category.png")));
        menu.setPreferredSize(new Dimension(170,28));
        menu.addActionListener(evt->{
            if(tbObat.getSelectedRow()!=-1){
                this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
                new CetakSuratRujukanLengkap().cetak(tbObat.getValueAt(tbObat.getSelectedRow(),5).toString());
                this.setCursor(Cursor.getDefaultCursor());
            }else{
                JOptionPane.showMessageDialog(null,"Maaf, silahkan pilih data SEP yang mau dicetak...!!!!");
            }
        });
        jPopupMenu1.add(menu);
    }

    private void MnSuratRujukanActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_MnSuratRujukanActionPerformed
        if(tbObat.getSelectedRow()!= -1){
            this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR)); 
            Map<String, Object> param = new HashMap<>();
            param.put("namars",akses.getnamars());
            param.put("alamatrs",akses.getalamatrs());
            param.put("kotars",akses.getkabupatenrs());
            param.put("propinsirs",akses.getpropinsirs());
            param.put("kontakrs",akses.getkontakrs());
            param.put("norujuk",tbObat.getValueAt(tbObat.getSelectedRow(),5).toString());
            param.put("logo",Sequel.cariGambar("select gambar.bpjs from gambar")); 
            Valid.MyReport("rptBridgingRujukanBPJS.jasper",param,"::[ Surat Rujukan Keluar VClaim ]::");
            this.setCursor(Cursor.getDefaultCursor());
        }else{
            JOptionPane.showMessageDialog(null,"Maaf, silahkan pilih data SEP yang mau dicetak...!!!!");
        }   
    }//GEN-LAST:event_MnSuratRujukanActionPerformed

    private void btnPPKRujukan1ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnPPKRujukan1ActionPerformed
        // RSPW: tipe rujukan Penuh memilih faskes dari blok 5. Faskes Tujuan Satu Sehat,
        // tipe Partial dan Rujuk Balik tetap memakai referensi faskes VClaim lama
        if(!isRujukanSatuSehat()){
            faskes.setSize(internalFrame1.getWidth()-20,internalFrame1.getHeight()-20);
            faskes.setLocationRelativeTo(internalFrame1);
            faskes.setVisible(true);
        }else if(TNoRawat.getText().trim().equals("")){
            Valid.textKosong(TNoRawat,"Pasien");
        }else if(KdPenyakit1.getText().trim().equals("")||NmPenyakit1.getText().trim().equals("")){
            Valid.textKosong(KdPenyakit1,"Diagnosa");
        }else if(btnPoli1.isEnabled()&&(KdPoli1.getText().trim().equals("")||NmPoli1.getText().trim().equals(""))){
            Valid.textKosong(KdPoli1,"Poli Tujuan");
        }else{
            // blok 5. Faskes Tujuan, kriteria diisi di blok 3-4 (tanpa pop-up)
            panelss.cariFaskes();
        }
    }//GEN-LAST:event_btnPPKRujukan1ActionPerformed

    private void btnPPKRujukan1KeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_btnPPKRujukan1KeyPressed
        // TODO add your handling code here:
    }//GEN-LAST:event_btnPPKRujukan1KeyPressed

    private void JenisPelayanan1ItemStateChanged(java.awt.event.ItemEvent evt) {//GEN-FIRST:event_JenisPelayanan1ItemStateChanged
        if(JenisPelayanan1.getSelectedIndex()==0){
            btnPoli1.setEnabled(false);
            KdPoli1.setText("");
            NmPoli1.setText("");
            btnPoli1.setVisible(false);
            KdPoli1.setVisible(false);
            NmPoli1.setVisible(false);
            LabelPoli1.setVisible(false);
        }else{
            btnPoli1.setEnabled(true);
            btnPoli1.setVisible(true);
            KdPoli1.setVisible(true);
            NmPoli1.setVisible(true);
            LabelPoli1.setVisible(true);
        }
    }//GEN-LAST:event_JenisPelayanan1ItemStateChanged

    private void JenisPelayanan1KeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_JenisPelayanan1KeyPressed
        // TODO add your handling code here:
    }//GEN-LAST:event_JenisPelayanan1KeyPressed

    private void btnDiagnosa1ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnDiagnosa1ActionPerformed
        penyakit.setSize(internalFrame1.getWidth()-20,internalFrame1.getHeight()-20);
        penyakit.setLocationRelativeTo(internalFrame1);
        penyakit.setVisible(true);
    }//GEN-LAST:event_btnDiagnosa1ActionPerformed

    private void btnDiagnosa1KeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_btnDiagnosa1KeyPressed
        // TODO add your handling code here:
    }//GEN-LAST:event_btnDiagnosa1KeyPressed

    private void btnPoli1ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnPoli1ActionPerformed
        poli.setSize(internalFrame1.getWidth()-20,internalFrame1.getHeight()-20);
        poli.setLocationRelativeTo(internalFrame1);
        poli.setVisible(true);
    }//GEN-LAST:event_btnPoli1ActionPerformed

    private void btnPoli1KeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_btnPoli1KeyPressed
        // TODO add your handling code here:
    }//GEN-LAST:event_btnPoli1KeyPressed

    private void TipeRujukanItemStateChanged(java.awt.event.ItemEvent evt) {//GEN-FIRST:event_TipeRujukanItemStateChanged
        // TODO add your handling code here:
    }//GEN-LAST:event_TipeRujukanItemStateChanged

    private void TipeRujukanActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_TipeRujukanActionPerformed
        // TODO add your handling code here:
    }//GEN-LAST:event_TipeRujukanActionPerformed

    private void TipeRujukanKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_TipeRujukanKeyPressed
        // TODO add your handling code here:
    }//GEN-LAST:event_TipeRujukanKeyPressed

    private void Catatan1KeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_Catatan1KeyPressed
        // TODO add your handling code here:
    }//GEN-LAST:event_Catatan1KeyPressed

    private void tbObatKeyReleased(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_tbObatKeyReleased
        if(tabMode.getRowCount()!=0){
            if((evt.getKeyCode()==KeyEvent.VK_ENTER)||(evt.getKeyCode()==KeyEvent.VK_UP)||(evt.getKeyCode()==KeyEvent.VK_DOWN)){
                try {
                    getData();
                } catch (java.lang.NullPointerException e) {
                }
            }
        }
    }//GEN-LAST:event_tbObatKeyReleased

    private void BtnSimpanActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnSimpanActionPerformed
        if (TNoRawat.getText().trim().equals("")) {
            Valid.textKosong(TNoRawat, "Pasien");
        } else if (TNoSep.getText().trim().equals("")) {
            Valid.textKosong(TNoSep, "Nomor Kartu");
        } else if (KdPpkRujukan1.getText().trim().equals("") || NmPpkRujukan1.getText().trim().equals("")) {
            Valid.textKosong(KdPpkRujukan1, "PPK Rujukan");
        } else if (KdPenyakit1.getText().trim().equals("") || NmPenyakit1.getText().trim().equals("")) {
            Valid.textKosong(KdPenyakit1, "Diagnosa");
        } else if (Catatan1.getText().trim().equals("")) {
            Valid.textKosong(Catatan1, "Catatan");
        } else if (isRujukanSatuSehat() && !rujukanss.siapSimpan(TNoRawat.getText(), KdPpkRujukan1.getText(), KdPenyakit1.getText())) {
            JOptionPane.showMessageDialog(null, rujukanss.getPesan());
        } else {
            boolean satusehat = isRujukanSatuSehat();
            try {
                rujukanss.setKeterangan("Rujukan ke " + NmPpkRujukan1.getText(), Catatan1.getText());
                headers = new HttpHeaders();
                // RSPW: vclaim-sisrute-rest wajib application/json
                headers.setContentType(satusehat ? MediaType.APPLICATION_JSON : MediaType.APPLICATION_FORM_URLENCODED);
                headers.add("X-Cons-ID", koneksiDB.CONSIDAPIBPJS());
                utc = String.valueOf(api.GetUTCdatetimeAsString());
                headers.add("X-Timestamp", utc);
                headers.add("X-Signature", api.getHmac(utc));
                headers.add("user_key", koneksiDB.USERKEYAPIBPJS());
                URL = satusehat ? rujukanss.getLink() + RujukanSatuSehatVClaim.URL_INSERT : link + "/Rujukan/2.0/insert";
//                user = "RSPW" + user;
                requestJson = "{"
                        + "\"request\": {"
                        + "\"t_rujukan\": {"
                        + "\"noSep\": \"" + TNoSep.getText() + "\","
                        + "\"tglRujukan\": \"" + Valid.SetTgl(TanggalRujukKeluar.getSelectedItem() + "") + "\","
                        + "\"tglRencanaKunjungan\": \"" + Valid.SetTgl(TanggalKunjungRujukan.getSelectedItem() + "") + "\","
                        + "\"ppkDirujuk\": \"" + KdPpkRujukan1.getText() + "\","
                        + "\"jnsPelayanan\": \"" + JenisPelayanan1.getSelectedItem().toString().substring(0, 1) + "\","
                        + "\"catatan\": \"" + Catatan1.getText() + "\","
                        + "\"diagRujukan\": \"" + KdPenyakit1.getText() + "\","
                        + "\"tipeRujukan\": \"" + TipeRujukan.getSelectedItem().toString().substring(0, 1) + "\","
                        + "\"poliRujukan\": \"" + KdPoli1.getText() + "\","
                        + "\"user\": \"" + user + "\""
                        + (satusehat ? ",\"satuSehatRujukan\": " + rujukanss.jsonInsert() : "")
                        + "}"
                        + "}"
                        + "}";
                System.out.println("JSON : " + requestJson);
                requestEntity = new HttpEntity(requestJson, headers);
                // RSPW: vclaim-sisrute-rest bisa mengirim response UTF-16, dibaca lewat RujukanSatuSehatVClaim.teks
                String hasil = satusehat
                        ? RujukanSatuSehatVClaim.teks(api.getRest().exchange(URL, HttpMethod.POST, requestEntity, byte[].class).getBody())
                        : api.getRest().exchange(URL, HttpMethod.POST, requestEntity, String.class).getBody();
                rujukanss.catatBpjs("Insert Rujukan", "POST", URL, requestJson, hasil, utc);
                root = mapper.readTree(hasil);
                nameNode = root.path("metaData");
                System.out.println("code : " + nameNode.path("code").asText());
                System.out.println("message : " + nameNode.path("message").asText());
                if (nameNode.path("code").asText().equals("200")) {
                    response = rujukanss.bacaResponse(root, utc);
                    //response = root.path("response");

                    if (Sequel.menyimpantf2("bridging_rujukan_bpjs", "?,?,?,?,?,?,?,?,?,?,?,?,?,?", "No.Rujukan", 14, new String[]{
                        TNoSep.getText(), Valid.SetTgl(TanggalRujukKeluar.getSelectedItem() + ""),
                        Valid.SetTgl(TanggalKunjungRujukan.getSelectedItem() + ""), KdPpkRujukan1.getText(), NmPpkRujukan1.getText(),
                        JenisPelayanan1.getSelectedItem().toString().substring(0, 1), Catatan1.getText(), KdPenyakit1.getText(), NmPenyakit1.getText(),
                        TipeRujukan.getSelectedItem().toString(), KdPoli1.getText(), NmPoli1.getText(), response.path("rujukan").path("noRujukan").asText(),
                        user
                    }) == true) {
                        if (satusehat) {
                            rujukanss.simpan(response.path("rujukan").path("noRujukan").asText(), response.path("rujukan"));
                            JOptionPane.showMessageDialog(null, "Rujukan berhasil disimpan\n\n"
                                    + "No. Rujukan VClaim : " + response.path("rujukan").path("noRujukan").asText() + "\n"
                                    + "No. Rujukan Satu Sehat : " + response.path("rujukan").path("noRujukanSatuSehat").asText() + "\n"
                                    + "ServiceRequest ID : " + response.path("rujukan").path("serviceRequestId").asText());
                        }
                        Sequel.menyimpan("rujuk", "'" + response.path("rujukan").path("noRujukan").asText() + "','"
                                + TNoRawat.getText() + "','" + NmPpkRujukan1.getText() + "','"
                                + Valid.SetTgl(TanggalRujukKeluar.getSelectedItem() + "") + "','"
                                + NmPenyakit1.getText() + "','" + Sequel.cariIsi("select reg_periksa.kd_dokter from reg_periksa where reg_periksa.no_rawat=?", TNoRawat.getText())
                                + "','-','-','" + Catatan1.getText() + "','12:00:01','-','-','-','-'", "No.Rujuk");
                        tampil();
                        emptTeks();
                        TabRujukan.setSelectedIndex(1);
                        this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
                        Map<String, Object> param = new HashMap<>();
                        param.put("namars", akses.getnamars());
                        param.put("alamatrs", akses.getalamatrs());
                        param.put("kotars", akses.getkabupatenrs());
                        param.put("propinsirs", akses.getpropinsirs());
                        param.put("kontakrs", akses.getkontakrs());
                        param.put("norujuk", response.path("rujukan").path("noRujukan").asText());
                        param.put("logo", Sequel.cariGambar("select gambar.bpjs from gambar"));
                        Valid.MyReport("rptBridgingRujukanBPJS.jasper", param, "::[ Surat Rujukan Keluar VClaim ]::");
                        this.setCursor(Cursor.getDefaultCursor());
                    }
                } else {
                    JOptionPane.showMessageDialog(null, satusehat ? RujukanSatuSehatVClaim.rapikanPesan(nameNode.path("message").asText()) : nameNode.path("message").asText());
                }
            } catch (Exception ex) {
                System.out.println("Notifikasi Bridging : " + ex);
                rujukanss.catatError("Insert Rujukan", "POST", URL, requestJson, ex);
                if (ex.toString().contains("UnknownHostException")) {
                    JOptionPane.showMessageDialog(null, "Koneksi ke server BPJS terputus...!");
                } else if (satusehat) {
                    JOptionPane.showMessageDialog(null, RujukanSatuSehatVClaim.pesanError(ex));
                }
            }
        }
    }//GEN-LAST:event_BtnSimpanActionPerformed

    private void BtnSimpanKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_BtnSimpanKeyPressed
        // TODO add your handling code here:
    }//GEN-LAST:event_BtnSimpanKeyPressed

    private void JenisPelayanan1ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_JenisPelayanan1ActionPerformed
        // TODO add your handling code here:
    }//GEN-LAST:event_JenisPelayanan1ActionPerformed

    /**
    * @param args the command line arguments
    */
    public static void main(String args[]) {
        java.awt.EventQueue.invokeLater(() -> {
            BPJSRujukanKeluarSatuSehat dialog = new BPJSRujukanKeluarSatuSehat(new javax.swing.JFrame(), true);
            dialog.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override
                public void windowClosing(java.awt.event.WindowEvent e) {
                    System.exit(0);
                }
            });
            dialog.setVisible(true);
        });
    }

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private widget.Button BtnAll;
    private widget.Button BtnCari;
    private widget.Button BtnEdit;
    private widget.Button BtnHapus;
    private widget.Button BtnKeluar;
    private widget.Button BtnPrint;
    private widget.Button BtnSimpan;
    private widget.TextBox Catatan1;
    private widget.Tanggal DTPCari1;
    private widget.Tanggal DTPCari2;
    private widget.ComboBox JenisPelayanan1;
    private widget.TextBox KdPenyakit1;
    private widget.TextBox KdPoli1;
    private widget.TextBox KdPpkRujukan1;
    private widget.Label LCount;
    private widget.Label LabelPoli1;
    private javax.swing.JMenuItem MnSuratRujukan;
    private widget.TextBox NmPenyakit1;
    private widget.TextBox NmPoli1;
    private widget.TextBox NmPpkRujukan1;
    private widget.TextBox NoRM;
    private widget.ScrollPane Scroll;
    private widget.TextBox TCari;
    private widget.TextBox TNama;
    private widget.TextBox TNoRawat;
    private widget.TextBox TNoSep;
    private widget.Tanggal TanggalKunjungRujukan;
    private widget.Tanggal TanggalRujukKeluar;
    private widget.ComboBox TipeRujukan;
    private widget.Button btnDiagnosa1;
    private widget.Button btnPPKRujukan1;
    private widget.Button btnPoli1;
    private widget.InternalFrame internalFrame1;
    private widget.InternalFrame internalFrame6;
    private widget.Label jLabel12;
    private widget.Label jLabel19;
    private widget.Label jLabel21;
    private widget.Label jLabel22;
    private widget.Label jLabel30;
    private widget.Label jLabel31;
    private widget.Label jLabel32;
    private widget.Label jLabel33;
    private widget.Label jLabel34;
    private widget.Label jLabel35;
    private widget.Label jLabel36;
    private widget.Label jLabel38;
    private widget.Label jLabel50;
    private widget.Label jLabel6;
    private widget.Label jLabel7;
    private javax.swing.JPanel jPanel3;
    private javax.swing.JPopupMenu jPopupMenu1;
    private widget.panelisi panelGlass8;
    private widget.panelisi panelGlass9;
    private widget.Table tbObat;
    // End of variables declaration//GEN-END:variables

    public void tampil() {
        Valid.tabelKosong(tabMode);
        try{
            ps=koneksi.prepareStatement(
                    "select bridging_rujukan_bpjs.no_sep, bridging_sep.no_rawat,bridging_sep.nomr,bridging_sep.nama_pasien,bridging_rujukan_bpjs.tglRujukan,"+
                    "bridging_rujukan_bpjs.no_rujukan,bridging_rujukan_bpjs.ppkDirujuk,bridging_rujukan_bpjs.nm_ppkDirujuk,"+
                    "if(bridging_rujukan_bpjs.jnsPelayanan='1','1. Rawat Inap','2. Rawat Jalan'),bridging_rujukan_bpjs.tipeRujukan,bridging_rujukan_bpjs.catatan,"+
                    "bridging_rujukan_bpjs.diagRujukan,bridging_rujukan_bpjs.nama_diagRujukan,bridging_rujukan_bpjs.poliRujukan,"+
                    "bridging_rujukan_bpjs.nama_poliRujukan,bridging_rujukan_bpjs.tglRencanaKunjungan,"+
                    "ifnull(bridging_rujukan_bpjs_satusehat.no_rujukan_satusehat,'') "+
                    "from bridging_sep inner join bridging_rujukan_bpjs on bridging_rujukan_bpjs.no_sep=bridging_sep.no_sep "+
                    "left join bridging_rujukan_bpjs_satusehat on bridging_rujukan_bpjs_satusehat.no_rujukan=bridging_rujukan_bpjs.no_rujukan where "+
                    "bridging_rujukan_bpjs.tglRujukan between ? and ? "+(TCari.getText().trim().equals("")?"":
                    "and (bridging_rujukan_bpjs.no_sep like ? or bridging_sep.no_rawat like ? or bridging_sep.nomr like ? or "+
                    "bridging_sep.nama_pasien like ? or bridging_rujukan_bpjs.no_rujukan like ? or bridging_rujukan_bpjs.ppkDirujuk like ? or "+
                    "bridging_rujukan_bpjs.nm_ppkDirujuk like ? or bridging_rujukan_bpjs.diagRujukan like ? or bridging_rujukan_bpjs.nama_diagRujukan like ? or "+
                    "bridging_rujukan_bpjs.poliRujukan like ? or bridging_rujukan_bpjs.nama_poliRujukan like ? or bridging_rujukan_bpjs.catatan like ?)")+
                    " order by bridging_rujukan_bpjs.tglRujukan");
            try {
                ps.setString(1,Valid.SetTgl(DTPCari1.getSelectedItem()+""));
                ps.setString(2,Valid.SetTgl(DTPCari2.getSelectedItem()+""));
                if(!TCari.getText().trim().equals("")){
                    ps.setString(3,"%"+TCari.getText().trim()+"%");
                    ps.setString(4,"%"+TCari.getText().trim()+"%");
                    ps.setString(5,"%"+TCari.getText().trim()+"%");
                    ps.setString(6,"%"+TCari.getText().trim()+"%");
                    ps.setString(7,"%"+TCari.getText().trim()+"%");
                    ps.setString(8,"%"+TCari.getText().trim()+"%");
                    ps.setString(9,"%"+TCari.getText().trim()+"%");
                    ps.setString(10,"%"+TCari.getText().trim()+"%");
                    ps.setString(11,"%"+TCari.getText().trim()+"%");
                    ps.setString(12,"%"+TCari.getText().trim()+"%");
                    ps.setString(13,"%"+TCari.getText().trim()+"%");
                    ps.setString(14,"%"+TCari.getText().trim()+"%");
                }
                rs=ps.executeQuery();
                while(rs.next()){
                    tabMode.addRow(new Object[]{
                        rs.getString(1),rs.getString(2),rs.getString(3),
                        rs.getString(4),rs.getString(5),rs.getString(6),
                        rs.getString(7),rs.getString(8),rs.getString(9),
                        rs.getString(10),rs.getString(11),rs.getString(12),
                        rs.getString(13),rs.getString(14),rs.getString(15),
                        rs.getString(16),rs.getString(17)
                    });
                }
            } catch (Exception e) {
                System.out.println("Notif : "+e);
            } finally{
                if(rs!=null){
                    rs.close();
                }
                if(ps!=null){
                    ps.close();
                }
            }
        }catch(SQLException e){
            System.out.println("Notifikasi : "+e);
        }
        int b=tabMode.getRowCount();
        LCount.setText(""+b);
    }

    public void emptTeks() {
        KdPpkRujukan1.setText("");
        NmPpkRujukan1.setText("");
        KdPoli1.setText("");
        NmPoli1.setText("");
        KdPenyakit1.setText("");
        NmPenyakit1.setText("");
        Catatan1.setText("");
        TNama.setText("");
        NoRM.setText("");
        TNoSep.setText("");
        TNoRawat.setText("");
        panelss.kosongkan();
    }

    

    private void getData() {
        if(tbObat.getSelectedRow()!= -1){
            // RSPW: untuk Edit tipe Penuh, blok 3-5 Satu Sehat diisi ulang
            panelss.kosongkan();
            TipeRujukan.setSelectedItem(tbObat.getValueAt(tbObat.getSelectedRow(),9).toString());
            KdPpkRujukan1.setText(tbObat.getValueAt(tbObat.getSelectedRow(),6).toString());
            NmPpkRujukan1.setText(tbObat.getValueAt(tbObat.getSelectedRow(),7).toString());
            KdPenyakit1.setText(tbObat.getValueAt(tbObat.getSelectedRow(),11).toString());
            NmPenyakit1.setText(tbObat.getValueAt(tbObat.getSelectedRow(),12).toString());
            KdPoli1.setText(tbObat.getValueAt(tbObat.getSelectedRow(),13).toString());
            NmPoli1.setText(tbObat.getValueAt(tbObat.getSelectedRow(),14).toString());
            JenisPelayanan1.setSelectedItem(tbObat.getValueAt(tbObat.getSelectedRow(),8).toString());
            Catatan1.setText(tbObat.getValueAt(tbObat.getSelectedRow(),10).toString());
            Valid.SetTgl(TanggalRujukKeluar,tbObat.getValueAt(tbObat.getSelectedRow(),4).toString());
            Valid.SetTgl(TanggalKunjungRujukan,tbObat.getValueAt(tbObat.getSelectedRow(),15).toString());
            TNoRawat.setText(tbObat.getValueAt(tbObat.getSelectedRow(),1).toString());
            TNoSep.setText(tbObat.getValueAt(tbObat.getSelectedRow(),0).toString());
            TNama.setText(tbObat.getValueAt(tbObat.getSelectedRow(),3).toString());
            NoRM.setText(tbObat.getValueAt(tbObat.getSelectedRow(),2).toString());
        }
    }
    
    public void isCek(){
        BtnSimpan.setEnabled(akses.getbpjs_rujukan_keluar());
        BtnHapus.setEnabled(akses.getbpjs_rujukan_keluar());
        BtnEdit.setEnabled(akses.getbpjs_rujukan_keluar());
        BtnPrint.setEnabled(akses.getbpjs_rujukan_keluar());
    }
    
    public void setRujukKeluar(String norwt, String nosep, String nama, String norm){
        TanggalRujukKeluar.setEnabled(false);
        TNoRawat.setText(norwt);
        TNoSep.setText(nosep);
        TNama.setText(nama);
        NoRM.setText(norm);
        TCari.setText(norwt);
        Valid.SetTgl(TanggalRujukKeluar,Sequel.cariIsi("select bse.tglsep FROM bridging_sep bse WHERE bse.no_sep =?", nosep));        
        if(Sequel.cariIsi("SELECT bse.jnspelayanan FROM bridging_sep bse WHERE bse.no_sep =?", nosep).equals("1")){
            JenisPelayanan1.setSelectedIndex(0);
            btnPoli1.setEnabled(false);
        }
    }
    
    /** RSPW: integrasi rujukan Satu Sehat hanya untuk tipe rujukan Penuh. */
    private boolean isRujukanSatuSehat(){
        return TipeRujukan.getSelectedIndex()==0;
    }

    public static class HttpEntityEnclosingDeleteRequest extends HttpEntityEnclosingRequestBase {
        public HttpEntityEnclosingDeleteRequest(final URI uri) {
            super();
            setURI(uri);
        }

        @Override
        public String getMethod() {
            return "DELETE";
        }
    }

    @Test
    public void bodyWithDeleteRequest() throws Exception {
        RestTemplate restTemplate = new RestTemplate();
        SSLContext sslContext = SSLContext.getInstance("SSL");
        javax.net.ssl.TrustManager[] trustManagers= {
            new X509TrustManager() {
                public X509Certificate[] getAcceptedIssuers() {return null;}
                public void checkServerTrusted(X509Certificate[] arg0, String arg1)throws CertificateException {}
                public void checkClientTrusted(X509Certificate[] arg0, String arg1)throws CertificateException {}
            }
        };
        sslContext.init(null,trustManagers , new SecureRandom());
        SSLSocketFactory sslFactory=new SSLSocketFactory(sslContext,SSLSocketFactory.ALLOW_ALL_HOSTNAME_VERIFIER);
        Scheme scheme=new Scheme("https",443,sslFactory);
    
        HttpComponentsClientHttpRequestFactory factory=new HttpComponentsClientHttpRequestFactory(){
            @Override
            protected HttpUriRequest createHttpUriRequest(HttpMethod httpMethod, URI uri) {
                if (HttpMethod.DELETE == httpMethod) {
                    return new BPJSRujukanKeluarSatuSehat.HttpEntityEnclosingDeleteRequest(uri);
                }
                return super.createHttpUriRequest(httpMethod, uri);
            }
        };
        factory.getHttpClient().getConnectionManager().getSchemeRegistry().register(scheme);
        restTemplate.setRequestFactory(factory);
        
        try {
            String norujukan=tbObat.getValueAt(tbObat.getSelectedRow(),5).toString();
            // RSPW: rujukan yang punya data Satu Sehat dihapus lewat endpoint baru, rujukan lama tetap lewat endpoint lama
            String jsonsatusehat=rujukanss.jsonHapus(norujukan);
            if(jsonsatusehat!=null){
                URL = rujukanss.getLink()+RujukanSatuSehatVClaim.URL_HAPUS;
            }else{
                URL = link+"/Rujukan/delete";
            }

            headers = new HttpHeaders();
            headers.setContentType(jsonsatusehat!=null?MediaType.APPLICATION_JSON:MediaType.APPLICATION_FORM_URLENCODED);
            headers.add("X-Cons-ID",koneksiDB.CONSIDAPIBPJS());
            utc=String.valueOf(api.GetUTCdatetimeAsString());
	    headers.add("X-Timestamp",utc);
	    headers.add("X-Signature",api.getHmac(utc));
            headers.add("user_key",koneksiDB.USERKEYAPIBPJS());
//            user="RSPW"+user;
            requestJson ="{" +
                            "\"request\": {" +
                                "\"t_rujukan\": {" +
                                    "\"noRujukan\": \""+norujukan+"\"," +
                                    "\"user\": \""+user+"\"" +
                                    (jsonsatusehat!=null?",\"satuSehatRujukan\": "+jsonsatusehat:"") +
                                "}" +
                            "}" +
                         "}";            
            String hasil=RujukanSatuSehatVClaim.teks(restTemplate.exchange(URL, HttpMethod.DELETE,new HttpEntity<String>(requestJson,headers), byte[].class).getBody());
            rujukanss.catatBpjs("Hapus Rujukan","DELETE",URL,requestJson,hasil,utc);
            root = mapper.readTree(hasil);
            nameNode = root.path("metaData");
            System.out.println("code : "+nameNode.path("code").asText());
            System.out.println("message : "+nameNode.path("message").asText());
            if(nameNode.path("code").asText().equals("200")){
                Sequel.meghapus("bridging_rujukan_bpjs","no_rujukan",norujukan);
                Sequel.meghapus("rujuk","no_rujuk",norujukan);
                rujukanss.hapus(norujukan);
                tampil();
                emptTeks();
            }else{
                JOptionPane.showMessageDialog(null,jsonsatusehat!=null?RujukanSatuSehatVClaim.rapikanPesan(nameNode.path("message").asText()):nameNode.path("message").asText());
            }
        } catch (Exception e) {            
            System.out.println("Notifikasi Bridging : "+e);
            rujukanss.catatError("Hapus Rujukan","DELETE",URL,requestJson,e);
            JOptionPane.showMessageDialog(null,RujukanSatuSehatVClaim.pesanError(e));
        }
    }
   
}
