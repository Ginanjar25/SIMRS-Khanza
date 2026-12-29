package modif;

import fungsi.akses;
import fungsi.koneksiDB;
import java.awt.Container;
import java.awt.Font;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JTable;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import javax.swing.table.DefaultTableModel;

/**
 * Harga obat netto pasien rawat inap. Pasien yang ditandai (side_db.ranap_obat_netto) memakai harga dasar obat
 * (kolom dasar sesuai HPPFARMASI) di form Validasi/Input Obat Ranap (DlgCariObat2), bukan harga per kelas kamar.
 * Hanya berlaku untuk obat yang diberikan setelah ditandai; obat yang sudah diberikan tetap dengan harga lama.
 * Penandaan dari menu klik kanan Kamar Inap, tercatat petugas, waktu dan alasan.
 */
public class ObatNettoRanap {
    private ObatNettoRanap(){
    }

    /** true bila pasien ditandai harga obat netto. Tabel belum ada dianggap tidak ditandai. */
    public static boolean isNetto(String norawat){
        return !info(norawat).equals("");
    }

    /** Keterangan penandaan "dd-mm-yyyy hh:mm oleh petugas, alasan", kosong bila tidak ditandai. */
    public static String info(String norawat){
        String hasil="";
        if(norawat==null||norawat.trim().equals("")){
            return hasil;
        }
        PreparedStatement ps=null;
        ResultSet rs=null;
        try {
            ps=koneksiDB.condb().prepareStatement(
                "select concat(date_format(ranap_obat_netto.waktu,'%d-%m-%Y %H:%i'),' oleh ',ranap_obat_netto.petugas,"+
                "if(ranap_obat_netto.alasan='','',concat(', alasan : ',ranap_obat_netto.alasan))) "+
                "from side_db.ranap_obat_netto where ranap_obat_netto.no_rawat=?");
            ps.setString(1,norawat);
            rs=ps.executeQuery();
            if(rs.next()){
                hasil=rs.getString(1);
            }
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
        } finally{
            tutup(rs,ps);
        }
        return hasil;
    }

    /** Menandai pasien memakai harga obat netto. */
    public static boolean tandai(String norawat,String alasan){
        return jalankan("insert into side_db.ranap_obat_netto(no_rawat,waktu,petugas,alasan) values(?,now(),?,?)",
                norawat,akses.getkode(),alasan==null?"":alasan.trim());
    }

    /** Membatalkan tanda harga obat netto. */
    public static boolean batalkan(String norawat){
        return jalankan("delete from side_db.ranap_obat_netto where no_rawat=?",norawat);
    }

    /** Mengganti kolom harga dengan kolom harga dasar pada tabel obat (dipakai DlgCariObat2). */
    public static void terapkan(DefaultTableModel tabel,int kolomharga,int kolomdasar){
        for(int i=0;i<tabel.getRowCount();i++){
            Object dasar=tabel.getValueAt(i,kolomdasar);
            if(dasar!=null&&!dasar.toString().trim().equals("")){
                tabel.setValueAt(dasar,i,kolomharga);
            }
        }
    }

    /**
     * Memasang menu "Tandai/Batalkan Harga Obat Netto" tepat di bawah menu acuan (popup Kamar Inap).
     * No. rawat diambil dari kolom 0 tabel pada baris terpilih.
     */
    public static void pasangMenu(JMenuItem acuan,final JTable tabel){
        final JMenuItem menu=new JMenuItem("Harga Obat Netto");
        menu.setBackground(acuan.getBackground());
        menu.setForeground(acuan.getForeground());
        menu.setFont(new Font("Tahoma",0,11));
        menu.setIcon(acuan.getIcon());
        menu.setHorizontalAlignment(acuan.getHorizontalAlignment());
        menu.setHorizontalTextPosition(acuan.getHorizontalTextPosition());
        menu.setPreferredSize(acuan.getPreferredSize());
        menu.setName("MnHargaObatNetto");
        menu.addActionListener(e -> ubahTanda(norawatTerpilih(tabel)));
        Container induk=acuan.getParent();
        if(induk==null){
            return;
        }
        int posisi=0;
        for(int i=0;i<induk.getComponentCount();i++){
            if(induk.getComponent(i)==acuan){
                posisi=i+1;
            }
        }
        induk.add(menu,posisi);
        if(induk instanceof javax.swing.JPopupMenu){
            ((javax.swing.JPopupMenu)induk).addPopupMenuListener(new PopupMenuListener() {
                @Override
                public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
                    menu.setText(isNetto(norawatTerpilih(tabel))?"Batalkan Harga Obat Netto":"Tandai Harga Obat Netto");
                }
                @Override
                public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {}
                @Override
                public void popupMenuCanceled(PopupMenuEvent e) {}
            });
        }
    }

    private static String norawatTerpilih(JTable tabel){
        if(tabel.getSelectedRow()<0){
            return "";
        }
        Object nilai=tabel.getValueAt(tabel.getSelectedRow(),0);
        return nilai==null?"":nilai.toString().trim();
    }

    private static void ubahTanda(String norawat){
        if(norawat.equals("")){
            JOptionPane.showMessageDialog(null,"Maaf, silahkan pilih dulu pasien...!!!");
            return;
        }
        String info=info(norawat);
        if(!info.equals("")){
            if(JOptionPane.showConfirmDialog(null,"Pasien "+norawat+" memakai harga obat netto sejak "+info+
                    ".\n\nBatalkan harga obat netto? Obat yang diberikan setelah ini kembali memakai harga kelas kamar.",
                    "Harga Obat Netto",JOptionPane.YES_NO_OPTION)==JOptionPane.YES_OPTION){
                if(batalkan(norawat)){
                    System.out.println("Notifikasi : harga obat netto "+norawat+" dibatalkan oleh "+akses.getkode());
                    JOptionPane.showMessageDialog(null,"Harga obat netto pasien "+norawat+" dibatalkan.");
                }
            }
            return;
        }
        String alasan=JOptionPane.showInputDialog(null,"Pasien "+norawat+" akan memakai harga obat netto (harga dasar) untuk obat yang diberikan setelah ini.\n"+
                "Obat yang sudah diberikan tetap dengan harga lama.\n\nAlasan :","Tandai Harga Obat Netto",JOptionPane.QUESTION_MESSAGE);
        if(alasan==null){
            return;
        }
        if(alasan.trim().equals("")){
            JOptionPane.showMessageDialog(null,"Alasan harus diisi.");
            return;
        }
        if(tandai(norawat,alasan)){
            System.out.println("Notifikasi : harga obat netto "+norawat+" ditandai oleh "+akses.getkode()+", alasan : "+alasan.trim());
            JOptionPane.showMessageDialog(null,"Pasien "+norawat+" ditandai harga obat netto.");
        }else{
            JOptionPane.showMessageDialog(null,"Gagal menandai harga obat netto. Pastikan tabel side_db.ranap_obat_netto sudah dibuat.");
        }
    }

    private static boolean jalankan(String sql,String... nilai){
        PreparedStatement ps=null;
        try {
            ps=koneksiDB.condb().prepareStatement(sql);
            for(int i=0;i<nilai.length;i++){
                ps.setString(i+1,nilai[i]);
            }
            ps.executeUpdate();
            return true;
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
            return false;
        } finally{
            tutup(null,ps);
        }
    }

    private static void tutup(ResultSet rs,PreparedStatement ps){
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
