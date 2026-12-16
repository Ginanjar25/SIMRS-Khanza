package modif;

import fungsi.akses;
import fungsi.koneksiDB;
import fungsi.sekuel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Frame;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.WindowConstants;
import javax.swing.border.TitledBorder;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableModel;

/**
 * Penanggung piutang karyawan pada billing ralan dan ranap (tabel piutang_karyawan_pasien).
 * Saat billing disimpan dengan akun PIUTANG KARYAWAN, kasir wajib memilih satu pegawai aktif
 * sebagai penanggung. Tanpa penanggung billing tidak bisa disimpan.
 */
public class PenanggungPiutangKaryawan {
    /** Nama akun piutang (akun_piutang.nama_bayar) yang wajib ada penanggungnya. */
    public static final String NAMA_AKUN="PIUTANG KARYAWAN";
    /** Indeks kolom tabModeAkunPiutang di DlgBilingRalan dan DlgBilingRanap. */
    private static final int KOLOM_NAMA_AKUN=0,KOLOM_PIUTANG=3;

    private static final sekuel Sequel=new sekuel();
    private final Connection koneksi=koneksiDB.condb();
    private PreparedStatement ps;
    private ResultSet rs;
    private String nikpenanggung="";

    /**
     * Dipanggil sebelum isSimpan(). Jika akun PIUTANG KARYAWAN terisi, tampilkan daftar pegawai aktif.
     * @return true jika boleh lanjut simpan (tidak ada piutang karyawan, atau penanggung sudah dipilih)
     */
    public boolean pilih(Component parent,TableModel tabelakunpiutang){
        nikpenanggung="";
        if(!adaPiutangKaryawan(tabelakunpiutang)){
            return true;
        }
        String nik=tampilDaftarPegawai(parent);
        if(nik==null){
            JOptionPane.showMessageDialog(parent,"Piutang karyawan wajib ada penanggungnya.\nSilahkan pilih karyawan penanggung terlebih dahulu...!!!");
            return false;
        }
        nikpenanggung=nik;
        return true;
    }

    /**
     * Menyimpan penanggung untuk satu baris detail_piutang_pasien, dipanggil di dalam transaksi isSimpan().
     * Akun selain PIUTANG KARYAWAN dilewati.
     * @return false jika gagal, agar transaksi dibatalkan
     */
    public boolean simpan(String norawat,String namabayar,double nominal){
        if(!isAkunKaryawan(namabayar)){
            return true;
        }
        if(nikpenanggung.equals("")){
            System.out.println("Notifikasi : penanggung piutang karyawan belum dipilih untuk "+norawat);
            return false;
        }
        return Sequel.menyimpantf2("piutang_karyawan_pasien (no_rawat,nama_bayar,nik,nominal,user_simpan)","?,?,?,?,?",5,new String[]{
            norawat,namabayar,nikpenanggung,Double.toString(nominal),akses.getkode()
        });
    }

    /** Menghapus penanggung saat nota salah dihapus. */
    public static void hapus(String norawat){
        Sequel.queryu2("delete from piutang_karyawan_pasien where no_rawat=?",1,new String[]{norawat});
    }

    private boolean adaPiutangKaryawan(TableModel tabel){
        for(int r=0;r<tabel.getRowCount();r++){
            Object nama=tabel.getValueAt(r,KOLOM_NAMA_AKUN);
            Object nilai=tabel.getValueAt(r,KOLOM_PIUTANG);
            if((nama!=null)&&isAkunKaryawan(nama.toString())&&(angka(nilai)>0)){
                return true;
            }
        }
        return false;
    }

    private boolean isAkunKaryawan(String namabayar){
        return (namabayar!=null)&&namabayar.trim().equalsIgnoreCase(NAMA_AKUN);
    }

    private double angka(Object nilai){
        try {
            return Double.parseDouble(nilai.toString());
        } catch (Exception e) {
            return 0;
        }
    }

    /** Daftar pegawai aktif untuk dipilih. Mengembalikan NIK, atau null jika dibatalkan. */
    private String tampilDaftarPegawai(Component parent){
        final JDialog windowPegawai=new JDialog((Frame) null,true);
        windowPegawai.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        windowPegawai.setUndecorated(true);
        windowPegawai.setResizable(false);
        windowPegawai.setSize(700,420);

        final String[] hasil={null};

        widget.InternalFrame panel=new widget.InternalFrame();
        panel.setBorder(BorderFactory.createTitledBorder(BorderFactory.createLineBorder(new Color(240,245,235)),"::[ Pilih Karyawan Penanggung Piutang ]::",TitledBorder.DEFAULT_JUSTIFICATION,TitledBorder.DEFAULT_POSITION,new Font("Tahoma",0,11),new Color(50,50,50)));
        panel.setLayout(null);

        widget.Label lblCari=new widget.Label();
        lblCari.setText("Cari NIK/Nama :");
        panel.add(lblCari);
        lblCari.setBounds(0,25,100,23);

        final widget.TextBox txtCari=new widget.TextBox();
        panel.add(txtCari);
        txtCari.setBounds(104,25,460,23);

        final DefaultTableModel tabMode=new DefaultTableModel(null,new Object[]{"NIK","Nama","Jabatan","Departemen"}){
            @Override public boolean isCellEditable(int rowIndex,int colIndex){
                return false;
            }
        };
        final widget.Table tbPegawai=new widget.Table();
        tbPegawai.setModel(tabMode);
        tbPegawai.getColumnModel().getColumn(0).setPreferredWidth(110);
        tbPegawai.getColumnModel().getColumn(1).setPreferredWidth(250);
        tbPegawai.getColumnModel().getColumn(2).setPreferredWidth(140);
        tbPegawai.getColumnModel().getColumn(3).setPreferredWidth(140);
        widget.ScrollPane scroll=new widget.ScrollPane();
        scroll.setOpaque(true);
        scroll.setViewportView(tbPegawai);
        panel.add(scroll);
        scroll.setBounds(10,55,680,315);

        widget.Button BtnCari=new widget.Button();
        BtnCari.setIcon(new ImageIcon(PenanggungPiutangKaryawan.class.getResource("/picture/accept.png")));
        BtnCari.setText("Cari");
        BtnCari.addActionListener(e -> tampilPegawai(tabMode,txtCari.getText().trim()));
        panel.add(BtnCari);
        BtnCari.setBounds(570,25,120,23);

        txtCari.addKeyListener(new KeyAdapter(){
            @Override public void keyPressed(KeyEvent e){
                if(e.getKeyCode()==KeyEvent.VK_ENTER){
                    tampilPegawai(tabMode,txtCari.getText().trim());
                }
            }
        });

        final Runnable ambilPilihan=() -> {
            if(tbPegawai.getSelectedRow()<0){
                JOptionPane.showMessageDialog(windowPegawai,"Silahkan pilih karyawan pada tabel...!!!");
            }else{
                hasil[0]=tabMode.getValueAt(tbPegawai.getSelectedRow(),0).toString();
                windowPegawai.dispose();
            }
        };
        tbPegawai.addMouseListener(new MouseAdapter(){
            @Override public void mouseClicked(MouseEvent e){
                if(e.getClickCount()==2){
                    ambilPilihan.run();
                }
            }
        });

        widget.Button BtnPilih=new widget.Button();
        BtnPilih.setIcon(new ImageIcon(PenanggungPiutangKaryawan.class.getResource("/picture/save-16x16.png")));
        BtnPilih.setMnemonic('P');
        BtnPilih.setText("Pilih");
        BtnPilih.setToolTipText("Alt+P");
        BtnPilih.addActionListener(e -> ambilPilihan.run());
        panel.add(BtnPilih);
        BtnPilih.setBounds(485,378,100,30);

        widget.Button BtnBatal=new widget.Button();
        BtnBatal.setIcon(new ImageIcon(PenanggungPiutangKaryawan.class.getResource("/picture/cross.png")));
        BtnBatal.setMnemonic('B');
        BtnBatal.setText("Batal");
        BtnBatal.setToolTipText("Alt+B");
        BtnBatal.addActionListener(e -> windowPegawai.dispose());
        panel.add(BtnBatal);
        BtnBatal.setBounds(590,378,100,30);

        tampilPegawai(tabMode,"");
        windowPegawai.getContentPane().add(panel,BorderLayout.CENTER);
        windowPegawai.setLocationRelativeTo(parent);
        windowPegawai.setVisible(true);
        return hasil[0];
    }

    /** Mengisi tabel dengan pegawai berstatus AKTIF sesuai kata kunci NIK/nama. */
    private void tampilPegawai(DefaultTableModel tabMode,String cari){
        tabMode.setRowCount(0);
        try {
            ps=koneksi.prepareStatement(
                "select pegawai.nik,pegawai.nama,pegawai.jbtn,departemen.nama as departemen from pegawai "+
                "left join departemen on pegawai.departemen=departemen.dep_id "+
                "where pegawai.stts_aktif='AKTIF' and (pegawai.nik like ? or pegawai.nama like ?) order by pegawai.nama");
            ps.setString(1,"%"+cari+"%");
            ps.setString(2,"%"+cari+"%");
            rs=ps.executeQuery();
            while(rs.next()){
                tabMode.addRow(new Object[]{rs.getString("nik"),rs.getString("nama"),rs.getString("jbtn"),rs.getString("departemen")});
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
                System.out.println("Notifikasi : "+e);
            }
        }
    }
}
