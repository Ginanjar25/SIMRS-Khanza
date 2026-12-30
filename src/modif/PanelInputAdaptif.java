package modif;

import java.awt.Container;
import java.awt.Insets;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;

/**
 * Tinggi panel input (PAGE_START) yang menyesuaikan tinggi jendela. Di monitor kecil panel input setinggi tetap
 * (misal 655) mendorong tombol ".: Input Data" dan panel tombol keluar layar sehingga tidak bisa diklik;
 * dengan kelas ini tinggi panel dibatasi sisa ruang, isi form tetap bisa digulir lewat scroll panel input.
 */
public class PanelInputAdaptif {
    private PanelInputAdaptif(){
    }

    /**
     * Tinggi panel input : maksimal, atau sisa tinggi induk dikurangi cadangan (panel tombol + tabel) bila lebih kecil.
     * Induk belum tampil (tinggi 0) mengembalikan maksimal; minimal 120.
     */
    public static int tinggi(Container induk,int maksimal,int cadangan){
        if(induk==null||induk.getHeight()<=0){
            return maksimal;
        }
        Insets tepi=induk.getInsets();
        int sisa=induk.getHeight()-tepi.top-tepi.bottom-cadangan;
        return Math.max(120,Math.min(maksimal,sisa));
    }

    /** Menjalankan aturUlang setiap kali induk berubah ukuran (dialog dibuka, di-resize, di-maximize). */
    public static void pasang(Container induk,Runnable aturUlang){
        induk.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                aturUlang.run();
            }
        });
    }
}
