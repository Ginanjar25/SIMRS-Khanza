package modif;

import java.awt.KeyboardFocusManager;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.swing.SwingUtilities;

/**
 * Catatan request dan response Apotek Online BPJS di memori (200 terakhir), termasuk GET dan transaksi
 * yang dibatalkan (trackerjson ikut ter-rollback bila simpan gagal). Ditampilkan oleh DlgLogApotekBPJS,
 * dibuka dengan Ctrl+Shift+L dari jendela SIMRS mana pun.
 */
public final class LogApotekBPJS {
    public static final int MAKS=200;

    /** Satu pasang request dan response. */
    public static class Catatan {
        public final Date waktu;
        public final String metode,url,request,response;
        public final long durasi;

        Catatan(String metode,String url,String request,String response,long durasi){
            this.waktu=new Date();
            this.metode=metode==null?"":metode;
            this.url=url==null?"":url;
            this.request=request==null?"":request;
            this.response=response==null?"":response;
            this.durasi=durasi;
        }
    }

    private static final LinkedList<Catatan> daftar=new LinkedList<>();
    private static final List<Runnable> pendengar=new CopyOnWriteArrayList<>();
    private static boolean pintasan=false;

    private LogApotekBPJS(){}

    /** @param response metaData + isi response yang sudah didekripsi; durasi dalam ms (-1 bila tidak diukur) */
    public static void catat(String metode,String url,String request,String response,long durasi){
        synchronized(daftar){
            daftar.addFirst(new Catatan(metode,url,request,response,durasi));
            while(daftar.size()>MAKS){
                daftar.removeLast();
            }
        }
        for(Runnable r:pendengar){
            SwingUtilities.invokeLater(r);
        }
    }

    /** Daftar catatan, terbaru di atas. */
    public static List<Catatan> semua(){
        synchronized(daftar){
            return new ArrayList<>(daftar);
        }
    }

    public static void bersihkan(){
        synchronized(daftar){
            daftar.clear();
        }
        for(Runnable r:pendengar){
            SwingUtilities.invokeLater(r);
        }
    }

    public static void dengar(Runnable r){ pendengar.add(r); }

    public static void lepas(Runnable r){ pendengar.remove(r); }

    /** Pasang pintasan Ctrl+Shift+L untuk membuka DlgLogApotekBPJS (cukup sekali). */
    public static synchronized void pasangPintasan(){
        if(pintasan){
            return;
        }
        pintasan=true;
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(e->{
            if(e.getID()==KeyEvent.KEY_PRESSED&&e.getKeyCode()==KeyEvent.VK_L&&e.isControlDown()&&e.isShiftDown()){
                SwingUtilities.invokeLater(DlgLogApotekBPJS::tampilkan);
                return true;
            }
            return false;
        });
    }
}
