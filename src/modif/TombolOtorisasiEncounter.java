package modif;

import fungsi.akses;
import java.awt.Container;
import java.awt.Dimension;
import javax.swing.Timer;

/**
 * Tombol Otorisasi di Registrasi untuk supervisor/IT : membuka daftar permintaan otorisasi Encounter.
 * Tampil hanya untuk user yang terdaftar di otorisator_encounter_satusehat (juga saat Encounter TPP mati, karena sakelar dinyalakan dari form ini); teksnya menampilkan jumlah
 * permintaan yang menunggu (hanya dihitung saat Encounter TPP aktif).
 */
public class TombolOtorisasiEncounter {
    private final OtorisasiEncounter otorisasi=new OtorisasiEncounter();
    private final widget.Button tombol=new widget.Button();
    private boolean otorisator=false;

    /** @param panel panel tombol bawah; tombol diselipkan sebelum komponen terakhir (tombol Keluar). */
    public void pasang(Container panel){
        if(!otorisasi.tersedia()){
            return;
        }
        tombol.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/accept.png")));
        tombol.setMnemonic('O');
        tombol.setText("Otorisasi");
        tombol.setToolTipText("Alt+O, daftar permintaan otorisasi Encounter untuk supervisor/IT");
        tombol.setPreferredSize(new Dimension(115,30));
        tombol.addActionListener(evt->DlgPermintaanOtorisasi.buka(tombol));
        panel.add(tombol,Math.max(0,panel.getComponentCount()-1));
        tombol.setVisible(false);
        //form dibuat saat aplikasi mulai, sebelum login : dicek seketika setiap form tampil, lalu berkala untuk jumlah menunggu
        panel.addHierarchyListener(evt->{
            if(((evt.getChangeFlags()&java.awt.event.HierarchyEvent.SHOWING_CHANGED)!=0)&&panel.isShowing()){
                segarkan();
            }
        });
        Timer berkala=new Timer(30000,evt->{
            if(panel.isShowing()){
                segarkan();
            }
        });
        berkala.start();
    }

    private void segarkan(){
        //tombol tetap tampil untuk otorisator walau sakelar mati, karena sakelar dinyalakan lewat form ini
        otorisator=!otorisasi.peran(akses.getkode()).equals("");
        tombol.setVisible(otorisator);
        if(otorisator){
            int jumlah=EncounterTPP.aktif()?otorisasi.jumlahMenunggu():0;
            tombol.setText(jumlah>0?"Otorisasi ("+jumlah+")":"Otorisasi");
        }
        tombol.getParent().revalidate();
    }
}
