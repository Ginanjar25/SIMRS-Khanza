package modif;

import fungsi.akses;
import fungsi.koneksiDB;
import fungsi.sekuel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Input diagnosa (ICD-10) dan prosedur (ICD-9-CM) di form SOAP Rawat Jalan dan Awal Medis IGD, tampilan mirip E-Klaim:
 * baris Primary di atas, Secondary di bawahnya sedikit menjorok.
 * Data langsung disimpan ke diagnosa_pasien / prosedur_pasien saat kode dipilih, dihapus,
 * atau dijadikan Primary (prioritas 1), tanpa menunggu tombol Simpan form.
 * Kotak cari yang kosong menampilkan saran: kode dari kunjungan pasien sebelumnya dan kode yang sering dipakai dokter.
 */
public class PanelIcdSoap extends JPanel {
    private static final Font HURUF=new Font("Tahoma",0,11);
    private static final Font HURUF_TEBAL=new Font("Tahoma",1,11);
    private static final Color WARNA_TEKS=new Color(50,50,50);
    private static final Color WARNA_GARIS=new Color(200,200,200);
    private final Connection koneksi=koneksiDB.condb();
    private final sekuel Sequel=new sekuel();
    private final String status;
    /** Tinggi bilah buka/tutup dan tinggi isi saat terbuka. */
    public static final int TINGGI_BILAH=22,TINGGI_ISI=135;
    /** Status buka/tutup terakhir, diingat selama aplikasi berjalan untuk form yang dibuka berikutnya. */
    private static boolean terakhirterbuka=true;
    private boolean terbuka=terakhirterbuka;
    /** Hak akses form pemakai, sebagai tambahan hak akses Diagnosa Pasien. */
    private final BooleanSupplier hakaksesform;
    private final BagianIcd bagianDiagnosa,bagianProsedur;
    private final JPanel isiPanel=new JPanel(new GridLayout(1,2));
    private final JLabel bilah=new JLabel();
    private Runnable saatBukaTutup;
    private String norawat="",norm="";

    /**
     * @param status       status rawat pada diagnosa_pasien/prosedur_pasien, "Ralan" atau "Ranap"
     * @param hakaksesform hak akses form pemakai; bila true, user boleh mengubah ICD walau tidak punya akses Diagnosa Pasien
     */
    public PanelIcdSoap(String status,BooleanSupplier hakaksesform){
        this.status=status;
        this.hakaksesform=hakaksesform;
        setLayout(new BorderLayout());
        setBackground(Color.WHITE);
        setBorder(BorderFactory.createMatteBorder(1,0,0,0,WARNA_GARIS));

        // Bilah judul: klik untuk buka/tutup, saat tertutup menampilkan ringkasan kode
        bilah.setFont(HURUF);
        bilah.setForeground(WARNA_TEKS);
        bilah.setOpaque(true);
        bilah.setBackground(new Color(240,245,240));
        bilah.setBorder(BorderFactory.createEmptyBorder(0,8,0,8));
        bilah.setPreferredSize(new Dimension(100,TINGGI_BILAH));
        bilah.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        bilah.setToolTipText("Klik untuk membuka/menutup input Diagnosa & Prosedur");
        bilah.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                setTerbuka(!terbuka);
            }
        });
        add(bilah,BorderLayout.PAGE_START);

        // Diagnosa di kiri, Prosedur di kanan agar hemat tinggi
        isiPanel.setBackground(Color.WHITE);
        bagianDiagnosa=new BagianIcd(true);
        bagianProsedur=new BagianIcd(false);
        bagianDiagnosa.setBorder(BorderFactory.createMatteBorder(0,0,0,1,WARNA_GARIS));
        isiPanel.add(bagianDiagnosa);
        isiPanel.add(bagianProsedur);
        add(isiPanel,BorderLayout.CENTER);
        isiPanel.setVisible(terbuka);
        perbaruiBilah();
    }

    /** Menampilkan diagnosa & prosedur milik no rawat tersebut. */
    public void setNoRawat(String norawat){
        this.norawat=norawat==null?"":norawat.trim();
        norm=this.norawat.equals("")?"":Sequel.cariIsi("select reg_periksa.no_rkm_medis from reg_periksa where reg_periksa.no_rawat=?",this.norawat);
        tampil();
    }

    public void tampil(){
        bagianDiagnosa.tampil();
        bagianProsedur.tampil();
        perbaruiBilah();
    }

    /**
     * Menyalin kode ICD dari kunjungan sebelumnya ke no rawat yang sedang tampil. Kode yang sudah ada dilewati,
     * dan user dimintai konfirmasi karena kode langsung tersimpan.
     * @param norawatasal no rawat kunjungan yang disalin
     * @param statusasal  status rawat kunjungan yang disalin, "Ralan" atau "Ranap"
     */
    public void salinDariRiwayat(String norawatasal,String statusasal){
        if(norawat.equals("")||norawat.equals(norawatasal)||!bolehUbah()){
            return;
        }
        List<String[]> diagnosabaru=bagianDiagnosa.kodeBelumAda(norawatasal,statusasal);
        List<String[]> prosedurbaru=bagianProsedur.kodeBelumAda(norawatasal,statusasal);
        if(diagnosabaru.isEmpty()&&prosedurbaru.isEmpty()){
            return;
        }
        StringBuilder pesan=new StringBuilder("Tambahkan juga ICD dari riwayat tersebut ke kunjungan ini ?\n");
        for(String[] baris:diagnosabaru){
            pesan.append("\nDiagnosa : ").append(baris[0]).append(" - ").append(baris[1]);
        }
        for(String[] baris:prosedurbaru){
            pesan.append("\nProsedur : ").append(baris[0]).append(" - ").append(baris[1]);
        }
        if(JOptionPane.showConfirmDialog(this,pesan.toString(),"Konfirmasi",JOptionPane.YES_NO_OPTION)==JOptionPane.YES_OPTION){
            for(String[] baris:diagnosabaru){
                bagianDiagnosa.simpanKode(baris[0]);
            }
            for(String[] baris:prosedurbaru){
                bagianProsedur.simpanKode(baris[0]);
            }
            tampil();
        }
    }

    /** Tinggi panel sesuai status buka/tutup, dipakai form induk untuk mengatur ukuran. */
    public int getTinggi(){
        return terbuka?TINGGI_BILAH+TINGGI_ISI:TINGGI_BILAH;
    }

    @Override
    public Dimension getPreferredSize(){
        return new Dimension(super.getPreferredSize().width,getTinggi());
    }

    /** Dipanggil setelah panel dibuka/ditutup, agar form induk menyesuaikan tinggi. */
    public void setSaatBukaTutup(Runnable saatBukaTutup){
        this.saatBukaTutup=saatBukaTutup;
    }

    public void setTerbuka(boolean buka){
        terbuka=buka;
        terakhirterbuka=buka;
        isiPanel.setVisible(terbuka);
        perbaruiBilah();
        if(saatBukaTutup!=null){
            saatBukaTutup.run();
        }
        revalidate();
        repaint();
    }

    private void perbaruiBilah(){
        String panah=terbuka?"\u25BC":"\u25BA";
        if(terbuka){
            bilah.setText("<html>"+panah+"&nbsp; <b>Diagnosa &amp; Prosedur</b> <font color='#888888'>(klik untuk menutup)</font></html>");
        }else{
            bilah.setText("<html>"+panah+"&nbsp; <b>Diagnosa:</b> "+ringkas(bagianDiagnosa.isi)+
                " &nbsp;&nbsp; <b>Prosedur:</b> "+ringkas(bagianProsedur.isi)+" &nbsp;<font color='#888888'>(klik untuk membuka)</font></html>");
        }
    }

    /** Daftar kode dipisah koma, kode pertama (Primary) ditebalkan. */
    private static String ringkas(List<String[]> daftar){
        if(daftar.isEmpty()){
            return "<font color='#888888'>-</font>";
        }
        StringBuilder sb=new StringBuilder();
        for(int i=0;i<daftar.size();i++){
            if(i>0){
                sb.append(", ");
            }
            sb.append(i==0?"<font color='#006EA0'><b>"+daftar.get(i)[0]+"</b></font>":daftar.get(i)[0]);
        }
        return sb.toString();
    }

    private static String html(String teks){
        return teks==null?"":teks.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");
    }

    /** Boleh menambah/menghapus ICD: hak akses Diagnosa Pasien atau hak akses form pemakai. */
    private boolean bolehUbah(){
        return akses.getdiagnosa_pasien()||hakaksesform.getAsBoolean();
    }

    /** Satu bagian: Diagnosa (ICD-10) atau Prosedur (ICD-9-CM). */
    private class BagianIcd extends JPanel {
        private final boolean diagnosa;
        private final String tabel,kolomkode;
        private final JPanel daftar=new JPanel();
        private JPanel panelcari;
        private final widget.TextBox TCari=new widget.TextBox();
        private final DefaultListModel<String[]> modelSaran=new DefaultListModel<>();
        private final JList<String[]> listSaran=new JList<>(modelSaran);
        private final JPopupMenu popupSaran=new JPopupMenu();
        private final Timer timerCari;
        private final List<String[]> isi=new ArrayList<>();
        /** Saran riwayat {kode,nama,keterangan}: dari kunjungan pasien sebelumnya lalu yang sering dipakai dokter. */
        private List<String[]> riwayat=new ArrayList<>();
        private String riwayatUntuk="";
        private boolean memuatRiwayat=false;
        private static final int MAKS_HINT=8;
        private final JPanel panelHint=new JPanel(new FlowLayout(FlowLayout.LEFT,3,0));

        private BagianIcd(boolean diagnosa){
            this.diagnosa=diagnosa;
            this.tabel=diagnosa?"diagnosa_pasien":"prosedur_pasien";
            this.kolomkode=diagnosa?"kd_penyakit":"kode";
            setLayout(new BorderLayout(0,2));
            setBackground(Color.WHITE);

            // Kepala: judul lalu kotak cari tepat di sebelahnya
            JLabel judul=new JLabel(diagnosa?
                "<html><b>Diagnosa</b> <font color='#888888'>ICD-10</font></html>":
                "<html><b>Prosedur</b> <font color='#888888'>ICD-9-CM</font></html>");
            judul.setFont(HURUF);
            judul.setForeground(WARNA_TEKS);
            judul.setPreferredSize(new Dimension(115,23));

            TCari.setBackground(new Color(255,255,235));
            TCari.setToolTipText(diagnosa?
                "Klik untuk melihat diagnosa riwayat pasien & yang sering dipakai dokter, atau ketik kode/nama diagnosa (min. 2 huruf)":
                "Klik untuk melihat prosedur riwayat pasien & yang sering dipakai dokter, atau ketik kode/nama prosedur (min. 2 huruf)");
            panelcari=new JPanel(new BorderLayout(0,2));
            panelcari.setOpaque(false);
            panelcari.add(TCari,BorderLayout.CENTER);
            // Tombol kode saran di bawah kotak cari: sekali klik langsung tersimpan
            panelHint.setOpaque(false);
            panelHint.setVisible(false);
            panelcari.add(panelHint,BorderLayout.PAGE_END);
            panelcari.setVisible(bolehUbah());

            JPanel kepala=new JPanel(new BorderLayout(4,0));
            kepala.setOpaque(false);
            kepala.setBorder(BorderFactory.createEmptyBorder(4,8,0,8));
            judul.setVerticalAlignment(JLabel.TOP);
            kepala.add(judul,BorderLayout.WEST);
            kepala.add(panelcari,BorderLayout.CENTER);
            add(kepala,BorderLayout.PAGE_START);

            daftar.setLayout(new BoxLayout(daftar,BoxLayout.Y_AXIS));
            daftar.setBackground(Color.WHITE);
            JPanel pembungkus=new PanelIkutLebar();
            pembungkus.setBackground(Color.WHITE);
            pembungkus.add(daftar,BorderLayout.PAGE_START);
            JScrollPane scroll=new JScrollPane(pembungkus);
            scroll.setBorder(BorderFactory.createEmptyBorder(0,8,2,4));
            scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
            scroll.getVerticalScrollBar().setUnitIncrement(16);
            scroll.setBackground(Color.WHITE);
            scroll.getViewport().setBackground(Color.WHITE);
            // Bila daftar tidak perlu di-scroll, roda mouse diteruskan ke form induk
            scroll.addMouseWheelListener(e->{
                if(!scroll.getVerticalScrollBar().isVisible()&&PanelIcdSoap.this.getParent()!=null){
                    PanelIcdSoap.this.getParent().dispatchEvent(SwingUtilities.convertMouseEvent(scroll,e,PanelIcdSoap.this.getParent()));
                }
            });
            add(scroll,BorderLayout.CENTER);

            listSaran.setFont(HURUF);
            listSaran.setFocusable(false);
            listSaran.setCellRenderer((list,nilai,index,dipilih,fokus)->{
                JLabel l=new JLabel(nilai[0]+"  -  "+nilai[1]);
                l.setFont(HURUF);
                l.setOpaque(true);
                l.setBorder(BorderFactory.createEmptyBorder(2,4,2,4));
                l.setBackground(dipilih?new Color(255,244,200):Color.WHITE);
                l.setForeground(WARNA_TEKS);
                return l;
            });
            listSaran.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    pilihSaran();
                }
            });
            JScrollPane scrollsaran=new JScrollPane(listSaran);
            scrollsaran.setPreferredSize(new Dimension(600,200));
            popupSaran.setFocusable(false);
            popupSaran.setLayout(new BorderLayout());
            popupSaran.add(scrollsaran,BorderLayout.CENTER);

            timerCari=new Timer(300,e->cariSaran());
            timerCari.setRepeats(false);
            TCari.getDocument().addDocumentListener(new DocumentListener() {
                @Override
                public void insertUpdate(DocumentEvent e) {timerCari.restart();}
                @Override
                public void removeUpdate(DocumentEvent e) {timerCari.restart();}
                @Override
                public void changedUpdate(DocumentEvent e) {timerCari.restart();}
            });
            // Kotak cari kosong diklik/difokus: tampilkan saran riwayat tanpa perlu mengetik
            TCari.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    if(TCari.getText().trim().equals("")){
                        tampilRiwayat();
                    }
                }
            });
            TCari.addFocusListener(new FocusAdapter() {
                @Override
                public void focusGained(FocusEvent e) {
                    // hanya pindah fokus di form yang sama, bukan saat jendela/dialog konfirmasi ditutup
                    if(e.getOppositeComponent()!=null&&!e.isTemporary()&&
                            SwingUtilities.getWindowAncestor(e.getOppositeComponent())==SwingUtilities.getWindowAncestor(TCari)&&
                            TCari.getText().trim().equals("")){
                        tampilRiwayat();
                    }
                }
            });
            TCari.addKeyListener(new KeyAdapter() {
                @Override
                public void keyPressed(KeyEvent e) {
                    if(e.getKeyCode()==KeyEvent.VK_DOWN&&!popupSaran.isVisible()&&TCari.getText().trim().equals("")){
                        tampilRiwayat();
                        e.consume();
                        return;
                    }
                    if(!popupSaran.isVisible()||modelSaran.isEmpty()){
                        return;
                    }
                    int baris=listSaran.getSelectedIndex();
                    if(e.getKeyCode()==KeyEvent.VK_DOWN){
                        listSaran.setSelectedIndex(Math.min(baris+1,modelSaran.size()-1));
                        listSaran.ensureIndexIsVisible(listSaran.getSelectedIndex());
                        e.consume();
                    }else if(e.getKeyCode()==KeyEvent.VK_UP){
                        listSaran.setSelectedIndex(Math.max(baris-1,0));
                        listSaran.ensureIndexIsVisible(listSaran.getSelectedIndex());
                        e.consume();
                    }else if(e.getKeyCode()==KeyEvent.VK_ENTER){
                        pilihSaran();
                        e.consume();
                    }else if(e.getKeyCode()==KeyEvent.VK_ESCAPE){
                        popupSaran.setVisible(false);
                        e.consume();
                    }
                }
            });
            tampilDaftar();
        }

        /** Mencari kode ICD sesuai ketikan, maksimal 50 baris. Kode yang ada di saran riwayat ditaruh paling atas. */
        private void cariSaran(){
            String kata=TCari.getText().trim();
            modelSaran.clear();
            if(kata.equals("")&&TCari.isFocusOwner()){
                // setelah memilih kode (teks dikosongkan), saran riwayat muncul lagi untuk kode berikutnya
                tampilRiwayat();
                return;
            }
            if(kata.length()<2){
                popupSaran.setVisible(false);
                return;
            }
            PreparedStatement ps=null;
            ResultSet rs=null;
            try {
                if(diagnosa){
                    ps=koneksi.prepareStatement(
                        "select penyakit.kd_penyakit,penyakit.nm_penyakit from penyakit where penyakit.kd_penyakit like ? or penyakit.nm_penyakit like ? "+
                        "order by penyakit.kd_penyakit limit 50");
                }else{
                    ps=koneksi.prepareStatement(
                        "select icd9.kode,icd9.deskripsi_panjang from icd9 where icd9.kode like ? or icd9.deskripsi_panjang like ? "+
                        "order by icd9.kode limit 50");
                }
                ps.setString(1,kata+"%");
                ps.setString(2,"%"+kata+"%");
                rs=ps.executeQuery();
                List<String[]> lain=new ArrayList<>();
                while(rs.next()){
                    String[] dikenal=cariRiwayat(rs.getString(1));
                    if(dikenal!=null){
                        modelSaran.addElement(dikenal);
                    }else{
                        lain.add(new String[]{rs.getString(1),rs.getString(2)});
                    }
                }
                for(String[] baris:lain){
                    modelSaran.addElement(baris);
                }
            } catch (Exception e) {
                System.out.println("Notifikasi : "+e);
            } finally{
                try {
                    if(rs!=null){
                        rs.close();
                    }
                    if(ps!=null){
                        ps.close();
                    }
                } catch (Exception e) {
                }
            }
            tampilPopup();
        }

        private void tampilPopup(){
            if(modelSaran.isEmpty()){
                popupSaran.setVisible(false);
            }else{
                listSaran.setSelectedIndex(0);
                listSaran.ensureIndexIsVisible(0);
                if(TCari.isShowing()){
                    popupSaran.show(TCari,0,TCari.getHeight());
                    TCari.requestFocusInWindow();
                }
            }
        }

        private String[] cariRiwayat(String kode){
            if(!riwayatUntuk.equals(norawat)){
                return null;
            }
            for(String[] baris:riwayat){
                if(baris[0].equals(kode)){
                    return baris;
                }
            }
            return null;
        }

        /** Popup saran riwayat (kode yang sudah ada di kunjungan ini tidak ditampilkan). */
        private void tampilRiwayat(){
            if(norawat.equals("")||!bolehUbah()||!TCari.isShowing()){
                return;
            }
            if(!riwayatUntuk.equals(norawat)){
                muatRiwayatLatar();
                return;
            }
            modelSaran.clear();
            for(String[] baris:saranBelumAda()){
                modelSaran.addElement(baris);
            }
            tampilPopup();
        }

        /** Memuat saran sekali per no rawat di belakang layar, lalu memperbarui tombol saran (dan popup bila kotak cari sedang aktif). */
        private void muatRiwayatLatar(){
            if(memuatRiwayat||norawat.equals("")||riwayatUntuk.equals(norawat)){
                return;
            }
            memuatRiwayat=true;
            final String norawatdimuat=norawat,normdimuat=norm;
            new Thread(()->{
                List<String[]> hasil=muatRiwayat(norawatdimuat,normdimuat);
                SwingUtilities.invokeLater(()->{
                    memuatRiwayat=false;
                    if(norawatdimuat.equals(norawat)){
                        riwayat=hasil;
                        riwayatUntuk=norawatdimuat;
                        perbaruiHint();
                        if(TCari.isFocusOwner()&&TCari.getText().trim().equals("")){
                            tampilRiwayat();
                        }
                    }else{
                        // pasien sudah berganti selama memuat
                        muatRiwayatLatar();
                    }
                });
            },"SaranIcdRiwayat").start();
        }

        /** Saran riwayat yang kodenya belum ada di kunjungan ini. */
        private List<String[]> saranBelumAda(){
            List<String[]> hasil=new ArrayList<>();
            if(!riwayatUntuk.equals(norawat)){
                return hasil;
            }
            for(String[] baris:riwayat){
                boolean ada=false;
                for(String[] tampil:isi){
                    if(tampil[0].equals(baris[0])){
                        ada=true;
                        break;
                    }
                }
                if(!ada){
                    hasil.add(baris);
                }
            }
            return hasil;
        }

        /** Tombol kode saran di bawah kotak cari (maks. 8): oranye = riwayat pasien, hijau tosca = sering dipakai dokter. */
        private void perbaruiHint(){
            panelHint.removeAll();
            List<String[]> saran=bolehUbah()?saranBelumAda():new ArrayList<>();
            for(int i=0;i<saran.size()&&i<MAKS_HINT;i++){
                final String[] baris=saran.get(i);
                boolean pasien=baris[2].startsWith("riwayat pasien");
                Color warna=pasien?new Color(200,110,0):new Color(0,130,130);
                JLabel tombol=new JLabel(baris[0]);
                tombol.setFont(new Font("Tahoma",0,10));
                tombol.setForeground(warna);
                tombol.setOpaque(true);
                tombol.setBackground(pasien?new Color(255,246,232):new Color(236,250,250));
                tombol.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(warna),BorderFactory.createEmptyBorder(0,4,0,4)));
                tombol.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                tombol.setToolTipText("<html>Klik untuk menambahkan<br><b>"+html(baris[0])+"</b> - "+html(baris[1])+"<br><font color='#008060'>"+html(baris[2])+"</font></html>");
                tombol.addMouseListener(new MouseAdapter() {
                    @Override
                    public void mouseClicked(MouseEvent e) {
                        popupSaran.setVisible(false);
                        tambah(baris[0]);
                    }
                });
                panelHint.add(tombol);
            }
            panelHint.setVisible(panelHint.getComponentCount()>0);
            panelHint.revalidate();
            panelHint.repaint();
        }

        /** Riwayat pasien (10 kode terakhir) lalu kode yang sering dipakai dokter 90 hari terakhir (15 terbanyak), tanpa duplikat. Panel Ralan hanya dari pemeriksaan rawat jalan. */
        private List<String[]> muatRiwayat(String norawatdimuat,String normdimuat){
            List<String[]> hasil=new ArrayList<>();
            String kode=diagnosa?"diagnosa_pasien.kd_penyakit":"prosedur_pasien.kode";
            String nama=diagnosa?"penyakit.nm_penyakit":"icd9.deskripsi_panjang";
            // panel rawat jalan hanya menyarankan kode dari pemeriksaan rawat jalan
            String hanyaralan=status.equals("Ralan")?" and "+tabel+".status='Ralan'":"";
            String gabung=diagnosa?
                "inner join diagnosa_pasien on diagnosa_pasien.no_rawat=reg_periksa.no_rawat"+hanyaralan+" inner join penyakit on penyakit.kd_penyakit=diagnosa_pasien.kd_penyakit ":
                "inner join prosedur_pasien on prosedur_pasien.no_rawat=reg_periksa.no_rawat"+hanyaralan+" inner join icd9 on icd9.kode=prosedur_pasien.kode ";
            PreparedStatement ps=null;
            ResultSet rs=null;
            try {
                if(!normdimuat.equals("")){
                    ps=koneksi.prepareStatement(
                        "select "+kode+","+nama+",count(*),date_format(max(reg_periksa.tgl_registrasi),'%d-%m-%Y') as terakhir from reg_periksa "+gabung+
                        "where reg_periksa.no_rkm_medis=? and reg_periksa.no_rawat<>? group by "+kode+","+nama+" "+
                        "order by max(reg_periksa.tgl_registrasi) desc,count(*) desc limit 10");
                    ps.setString(1,normdimuat);
                    ps.setString(2,norawatdimuat);
                    rs=ps.executeQuery();
                    while(rs.next()){
                        hasil.add(new String[]{rs.getString(1),rs.getString(2),"riwayat pasien "+rs.getInt(3)+"x, terakhir "+rs.getString(4)});
                    }
                    rs.close();
                    ps.close();
                }
                String kddokter=Sequel.cariIsi("select dokter.kd_dokter from dokter where dokter.kd_dokter=?",akses.getkode());
                if(kddokter.equals("")){
                    kddokter=Sequel.cariIsi("select reg_periksa.kd_dokter from reg_periksa where reg_periksa.no_rawat=?",norawatdimuat);
                }
                if(!kddokter.equals("")){
                    ps=koneksi.prepareStatement(
                        "select "+kode+","+nama+",count(*) from reg_periksa "+gabung+
                        "where reg_periksa.kd_dokter=? and reg_periksa.tgl_registrasi>=date_sub(curdate(),interval 90 day) group by "+kode+","+nama+" "+
                        "order by count(*) desc limit 15");
                    ps.setString(1,kddokter);
                    rs=ps.executeQuery();
                    while(rs.next()){
                        boolean ada=false;
                        for(String[] baris:hasil){
                            if(baris[0].equals(rs.getString(1))){
                                ada=true;
                                break;
                            }
                        }
                        if(!ada){
                            hasil.add(new String[]{rs.getString(1),rs.getString(2),"sering dipakai dokter "+rs.getInt(3)+"x"});
                        }
                    }
                }
            } catch (Exception e) {
                System.out.println("Notifikasi : "+e);
            } finally{
                try {
                    if(rs!=null){
                        rs.close();
                    }
                    if(ps!=null){
                        ps.close();
                    }
                } catch (Exception e) {
                }
            }
            return hasil;
        }

        private void pilihSaran(){
            String[] dipilih=listSaran.getSelectedValue();
            popupSaran.setVisible(false);
            if(dipilih==null){
                return;
            }
            tambah(dipilih[0]);
            TCari.setText("");
            TCari.requestFocusInWindow();
        }

        /** Menyimpan kode baru dengan prioritas terakhir (Primary bila belum ada). */
        private void tambah(String kode){
            if(norawat.equals("")){
                JOptionPane.showMessageDialog(null,"Silahkan pilih pasien terlebih dahulu...!");
                return;
            }
            for(String[] baris:isi){
                if(baris[0].equals(kode)){
                    JOptionPane.showMessageDialog(null,"Kode "+kode+" sudah ada...!");
                    return;
                }
            }
            simpanKode(kode);
            tampil();
        }

        private void simpanKode(String kode){
            String prioritas=Sequel.cariIsi("select ifnull(max("+tabel+".prioritas)+1,1) from "+tabel+" where "+tabel+".no_rawat=? and "+tabel+".status='"+status+"'",norawat);
            if(diagnosa){
                String statuspenyakit=Sequel.cariInteger(
                    "select count(diagnosa_pasien.kd_penyakit) from diagnosa_pasien inner join reg_periksa on diagnosa_pasien.no_rawat=reg_periksa.no_rawat "+
                    "where reg_periksa.no_rkm_medis=? and diagnosa_pasien.kd_penyakit=?",norm,kode)>0?"Lama":"Baru";
                Sequel.menyimpantf("diagnosa_pasien","?,?,?,?,?","Diagnosa",5,new String[]{
                    norawat,kode,status,prioritas,statuspenyakit
                });
            }else{
                Sequel.menyimpantf("prosedur_pasien","?,?,?,?","Prosedur",4,new String[]{
                    norawat,kode,status,prioritas
                });
            }
        }

        /** Kode pada kunjungan lain yang belum ada di daftar yang sedang tampil. */
        private List<String[]> kodeBelumAda(String norawatasal,String statusasal){
            List<String[]> hasil=new ArrayList<>();
            for(String[] baris:ambilKode(norawatasal,statusasal)){
                boolean ada=false;
                for(String[] tampil:isi){
                    if(tampil[0].equals(baris[0])){
                        ada=true;
                    }
                }
                if(!ada){
                    hasil.add(baris);
                }
            }
            return hasil;
        }

        private void hapus(String kode,String nama){
            if(JOptionPane.showConfirmDialog(null,"Hapus "+kode+" - "+nama+" ?","Konfirmasi",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION){
                return;
            }
            if(Sequel.queryu2tf("delete from "+tabel+" where no_rawat=? and "+kolomkode+"=? and status=?",3,new String[]{norawat,kode,status})){
                List<String> urutan=new ArrayList<>();
                for(String[] baris:isi){
                    if(!baris[0].equals(kode)){
                        urutan.add(baris[0]);
                    }
                }
                simpanUrutan(urutan);
            }
            tampil();
        }

        /** Menjadikan kode tersebut Primary, yang lain bergeser ke bawah. */
        private void jadikanPrimary(String kode){
            List<String> urutan=new ArrayList<>();
            urutan.add(kode);
            for(String[] baris:isi){
                if(!baris[0].equals(kode)){
                    urutan.add(baris[0]);
                }
            }
            simpanUrutan(urutan);
            tampil();
        }

        /** Mengisi ulang prioritas 1..n sesuai urutan. */
        private void simpanUrutan(List<String> urutan){
            for(int i=0;i<urutan.size();i++){
                Sequel.queryu2tf("update "+tabel+" set prioritas=? where no_rawat=? and "+kolomkode+"=? and status=?",4,new String[]{
                    String.valueOf(i+1),norawat,urutan.get(i),status
                });
            }
        }

        private void tampil(){
            panelcari.setVisible(bolehUbah());
            isi.clear();
            if(!norawat.equals("")){
                isi.addAll(ambilKode(norawat,status));
            }
            tampilDaftar();
            perbaruiHint();
            muatRiwayatLatar();
            perbaruiBilah();
        }

        /** Mengambil {kode,nama} milik satu no rawat, urut prioritas. */
        private List<String[]> ambilKode(String norawatdicari,String statusdicari){
            List<String[]> hasil=new ArrayList<>();
            PreparedStatement ps=null;
            ResultSet rs=null;
            try {
                if(diagnosa){
                    ps=koneksi.prepareStatement(
                        "select diagnosa_pasien.kd_penyakit,penyakit.nm_penyakit from diagnosa_pasien inner join penyakit on diagnosa_pasien.kd_penyakit=penyakit.kd_penyakit "+
                        "where diagnosa_pasien.no_rawat=? and diagnosa_pasien.status=? order by diagnosa_pasien.prioritas");
                }else{
                    ps=koneksi.prepareStatement(
                        "select prosedur_pasien.kode,icd9.deskripsi_panjang from prosedur_pasien inner join icd9 on prosedur_pasien.kode=icd9.kode "+
                        "where prosedur_pasien.no_rawat=? and prosedur_pasien.status=? order by prosedur_pasien.prioritas");
                }
                ps.setString(1,norawatdicari);
                ps.setString(2,statusdicari);
                rs=ps.executeQuery();
                while(rs.next()){
                    hasil.add(new String[]{rs.getString(1),rs.getString(2)});
                }
            } catch (Exception e) {
                System.out.println("Notifikasi : "+e);
            } finally{
                try {
                    if(rs!=null){
                        rs.close();
                    }
                    if(ps!=null){
                        ps.close();
                    }
                } catch (Exception e) {
                }
            }
            return hasil;
        }

        /** Menyusun daftar: Primary paling atas, Secondary di bawahnya sedikit menjorok. */
        private void tampilDaftar(){
            daftar.removeAll();
            if(isi.isEmpty()){
                JLabel kosong=new JLabel(norawat.equals("")?"-":"Belum ada "+(diagnosa?"diagnosa":"prosedur"));
                kosong.setFont(HURUF);
                kosong.setForeground(Color.GRAY);
                kosong.setBorder(BorderFactory.createEmptyBorder(4,2,4,0));
                kosong.setAlignmentX(LEFT_ALIGNMENT);
                daftar.add(kosong);
            }else{
                for(int i=0;i<isi.size();i++){
                    daftar.add(barisIcd(isi.get(i),i==0));
                }
            }
            daftar.revalidate();
            daftar.repaint();
        }

        /** Satu baris: [kode] nama ... status ×. Nama panjang dipotong, lengkapnya di tooltip. */
        private JPanel barisIcd(String[] data,boolean primary){
            final String kode=data[0],nama=data[1];
            JPanel baris=new JPanel(new BorderLayout(6,0));
            baris.setOpaque(true);
            baris.setBackground(primary?new Color(235,245,255):Color.WHITE);
            baris.setAlignmentX(LEFT_ALIGNMENT);
            baris.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0,primary?0:18,1,0,Color.WHITE),
                BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0,0,1,0,new Color(235,235,235)),
                    BorderFactory.createEmptyBorder(2,4,2,4))));
            baris.setMaximumSize(new Dimension(Integer.MAX_VALUE,24));

            JLabel lkode=new JLabel(kode);
            lkode.setFont(HURUF_TEBAL);
            lkode.setHorizontalAlignment(JLabel.CENTER);
            lkode.setOpaque(true);
            lkode.setBackground(primary?new Color(0,110,160):new Color(240,250,250));
            lkode.setForeground(primary?Color.WHITE:new Color(0,90,90));
            lkode.setBorder(BorderFactory.createLineBorder(primary?new Color(0,110,160):new Color(0,150,150)));
            lkode.setPreferredSize(new Dimension(52,18));
            baris.add(lkode,BorderLayout.WEST);

            JLabel lnama=new JLabel(nama);
            lnama.setFont(primary?HURUF_TEBAL:HURUF);
            lnama.setForeground(WARNA_TEKS);
            lnama.setToolTipText(kode+" - "+nama);
            baris.add(lnama,BorderLayout.CENTER);

            JPanel kanan=new JPanel(new FlowLayout(FlowLayout.RIGHT,4,0));
            kanan.setOpaque(false);
            JLabel lstatus=new JLabel(primary?"Primary":"Secondary");
            lstatus.setFont(new Font("Tahoma",0,10));
            lstatus.setForeground(primary?new Color(0,110,160):Color.GRAY);
            if(!primary&&bolehUbah()){
                lstatus.setToolTipText("Klik untuk menjadikan Primary");
                lstatus.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                lstatus.addMouseListener(new MouseAdapter() {
                    @Override
                    public void mouseClicked(MouseEvent e) {
                        jadikanPrimary(kode);
                    }
                });
            }
            kanan.add(lstatus);

            if(bolehUbah()){
                JLabel lhapus=new JLabel("\u00D7");
                lhapus.setFont(new Font("Tahoma",1,13));
                lhapus.setForeground(new Color(200,50,50));
                lhapus.setToolTipText("Hapus "+kode);
                lhapus.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                lhapus.addMouseListener(new MouseAdapter() {
                    @Override
                    public void mouseClicked(MouseEvent e) {
                        hapus(kode,nama);
                    }
                });
                kanan.add(lhapus);
            }
            baris.add(kanan,BorderLayout.EAST);
            return baris;
        }
    }

    /** Panel di dalam JScrollPane yang lebarnya mengikuti viewport, agar label panjang terpotong bukan melebar. */
    private static class PanelIkutLebar extends JPanel implements Scrollable {
        private PanelIkutLebar(){
            super(new BorderLayout());
        }
        @Override
        public Dimension getPreferredScrollableViewportSize() {return getPreferredSize();}
        @Override
        public int getScrollableUnitIncrement(Rectangle r,int orientasi,int arah) {return 16;}
        @Override
        public int getScrollableBlockIncrement(Rectangle r,int orientasi,int arah) {return r.height;}
        @Override
        public boolean getScrollableTracksViewportWidth() {return true;}
        @Override
        public boolean getScrollableTracksViewportHeight() {return false;}
    }
}
