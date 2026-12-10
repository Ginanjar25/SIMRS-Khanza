package modif;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Penulisan log System.out (RedirectSystemOutToDatabase) di thread background.
 * Sebelumnya setiap baris System.out langsung ditulis ke file NAS/lokal di thread yang mencetak (termasuk thread
 * tampilan), sekitar 60 ms per baris, sehingga form yang banyak mencetak log (misal SEP BPJS) terasa lambat.
 * Isi dan tujuan log tetap sama, urutan baris tetap terjaga (satu thread penulis). Waktu yang tercatat di file
 * adalah waktu baris ditulis, biasanya hanya selisih beberapa milidetik dari waktu dicetak.
 */
public class LogSystemOutAsinkron {
    /** Antrean dibatasi agar memori aman bila NAS lambat; bila penuh, baris ditulis langsung oleh thread pemanggil. */
    private static final ThreadPoolExecutor pelaksana=new ThreadPoolExecutor(1,1,0L,TimeUnit.MILLISECONDS,
            new LinkedBlockingQueue<Runnable>(10000),r -> {
                Thread t=new Thread(r,"LogSystemOut");
                t.setDaemon(true);
                return t;
            },new ThreadPoolExecutor.CallerRunsPolicy());

    static{
        // Saat aplikasi ditutup, tunggu sebentar agar log yang masih antre tetap tertulis.
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                pelaksana.shutdown();
                pelaksana.awaitTermination(5,TimeUnit.SECONDS);
            } catch (Exception e) {
                // diabaikan, aplikasi sedang ditutup
            }
        },"LogSystemOutTutup"));
    }

    /** Menjalankan penulisan satu baris log di background; bila pelaksana sudah ditutup, ditulis langsung. */
    public static void jalankan(Runnable tulis){
        if(!pelaksana.isShutdown()){
            try {
                pelaksana.execute(() -> {
                    try {
                        tulis.run();
                    } catch (Exception e) {
                        // gagal menulis log tidak boleh menghentikan thread penulis
                    }
                });
                return;
            } catch (Exception e) {
                // pelaksana sudah ditutup, tulis langsung
            }
        }
        tulis.run();
    }
}
