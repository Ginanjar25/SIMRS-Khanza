package modif;

import fungsi.WarnaTableIGD;
import java.awt.Color;
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.HashMap;
import java.util.Map;
import javax.swing.JTable;
import javax.swing.Timer;

/**
 * Warna tabel IGD ditambah tanda baris IGD yang NIK/IHS dan Encounter-nya belum tuntas (tabel pantau_igd_ihs) :
 * kuning selama masih dalam batas waktu, merah bila sudah lewat. Kolom No.Rawat dan Tanggal tetap memakai
 * warna asli (fingerprint BPJS, readmisi). Daftar dibaca ulang saat tabel dimuat dan tiap 60 detik.
 */
public class WarnaTablePantauIGD extends WarnaTableIGD {
    private static final Color KUNING=new Color(255,236,179),MERAH=new Color(255,183,178);
    private final PantauIgdIhs pantau=new PantauIgdIhs();
    //no_rawat belum tuntas -> true bila sudah lewat batas waktu
    private volatile Map<String,Boolean> belum=new HashMap<>();
    private final int kolomNoRawat;

    public WarnaTablePantauIGD(final JTable tabel,int kolomNoRawat){
        this.kolomNoRawat=kolomNoRawat;
        Timer ulang=new Timer(60000,new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if(tabel.isShowing()){
                    muat();
                    tabel.repaint();
                }
            }
        });
        ulang.start();
        //Encounter selesai dikirim (lampu sudah menandai tuntas) : warna baris ikut diperbarui
        EncounterTPP.saatSelesai(new Runnable() {
            @Override
            public void run() {
                if(tabel.isShowing()){
                    muat();
                    tabel.repaint();
                }
            }
        });
    }

    /** Membaca ulang daftar No.Rawat yang belum tuntas. */
    public void muat(){
        belum=pantau.semuaBelumTuntas();
    }

    @Override
    public Component getTableCellRendererComponent(JTable table,Object value,boolean isSelected,boolean hasFocus,int row,int column){
        Component component=super.getTableCellRendererComponent(table,value,isSelected,hasFocus,row,column);
        if((column==2)||(column==3)||belum.isEmpty()){
            return component;
        }
        Object noRawat=table.getValueAt(row,kolomNoRawat);
        Boolean lewat=(noRawat==null)?null:belum.get(noRawat.toString());
        if(lewat!=null){
            component.setBackground(lewat?MERAH:KUNING);
        }
        return component;
    }
}
