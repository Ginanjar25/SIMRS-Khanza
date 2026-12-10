package modif;

import bridging.ApiBPJS;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fungsi.koneksiDB;
import java.awt.Component;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;

/**
 * Riwayat SEP di form BPJSDataSEP diambil di background, 3 rentang 90 hari sekaligus (paralel),
 * dipanggil dari BPJSDataSEP.tampilkanRiwayatSep(). Versi sebelumnya mengambil 3 rentang berurutan di thread UI,
 * sehingga form menunggu 3 request (atau lebih bila ada lanjutan) sebelum lanjut mengambil rujukan FKTP/RS.
 * Aturan pengambilan: rentang 90 hari mundur dari hari ini, ambil lanjutan bila hasil penuh (10 data), buang noSep
 * ganda, urutan baris rentang terbaru dulu, lalu cek SKDP pada SEP terbaru. Baris tabel tetap dibuat method form.
 * Catatan thread: koneksiDB dan ApiBPJS (getHmac/Decrypt) tidak aman dipakai bersama antar thread,
 * sehingga key dibaca dan ApiBPJS dibuat di thread UI, satu ApiBPJS untuk setiap rentang.
 */
public class RiwayatSepParalel {
    private static final int JUMLAH_RENTANG=3;
    private static final int HARI_PER_RENTANG=90; // endpoint HistoriPelayanan hanya menerima rentang maks 90 hari
    private static final int MAKS_DATA_PER_REQUEST=10; // endpoint hanya mengembalikan 10 SEP terbaru per request
    private static final ObjectMapper mapper=new ObjectMapper();
    private static final ExecutorService pekerja=Executors.newCachedThreadPool(r->{
        Thread t=new Thread(r,"RiwayatSepBPJS");
        t.setDaemon(true);
        return t;
    });
    /** Nomor permintaan terakhir per tabel, agar hasil permintaan lama tidak menimpa hasil yang baru. */
    private static final Map<DefaultTableModel,Integer> permintaanterakhir=new WeakHashMap<>();

    /** Hasil satu rentang 90 hari. */
    private static class HasilRentang {
        private final List<JsonNode> daftarsep=new ArrayList<>();
        private boolean koneksiputus=false;
    }

    /**
     * Mengosongkan tabel riwayat lalu mengambil riwayat SEP di background. Dipanggil dari thread UI.
     * @param link        URL API VClaim
     * @param nopeserta   nomor kartu peserta
     * @param tabel       model tabel riwayat SEP
     * @param induk       komponen form, popup dilewati bila form sudah ditutup
     * @param tambahbaris method form untuk menambah satu baris (nomor urut, SEP)
     * @param cekskdp     method form untuk cek SKDP pada SEP terbaru
     */
    public static void tampilkan(String link,String nopeserta,DefaultTableModel tabel,Component induk,
            BiConsumer<Integer,JsonNode> tambahbaris,Consumer<JsonNode> cekskdp){
        tabel.setRowCount(0);
        Integer sebelumnya=permintaanterakhir.get(tabel);
        final int nomor=(sebelumnya==null)?1:sebelumnya+1;
        permintaanterakhir.put(tabel,nomor);

        final String consid=koneksiDB.CONSIDAPIBPJS();
        final String userkey=koneksiDB.USERKEYAPIBPJS();
        final List<ApiBPJS> daftarapi=new ArrayList<>();
        final List<LocalDate[]> daftarrentang=new ArrayList<>();
        LocalDate tglAkhir=LocalDate.now();
        for(int n=0;n<JUMLAH_RENTANG;n++){
            LocalDate tglMulai=tglAkhir.minusDays(HARI_PER_RENTANG-1);
            daftarrentang.add(new LocalDate[]{tglMulai,tglAkhir});
            daftarapi.add(new ApiBPJS());
            tglAkhir=tglMulai.minusDays(1);
        }

        pekerja.execute(()->{
            List<Future<HasilRentang>> daftarproses=new ArrayList<>();
            for(int n=0;n<JUMLAH_RENTANG;n++){
                final ApiBPJS api=daftarapi.get(n);
                final LocalDate[] rentang=daftarrentang.get(n);
                daftarproses.add(pekerja.submit(()->ambilRentang(api,link,consid,userkey,nopeserta,rentang[0],rentang[1])));
            }
            final List<HasilRentang> daftarhasil=new ArrayList<>();
            for(Future<HasilRentang> proses:daftarproses){
                try {
                    daftarhasil.add(proses.get());
                } catch (Exception e) {
                    System.out.println("Notifikasi Peserta : "+e);
                }
            }
            SwingUtilities.invokeLater(()->terapkan(nomor,daftarhasil,tabel,induk,tambahbaris,cekskdp));
        });
    }

    /** Mengisi tabel di thread UI dengan urutan sama seperti versi asli (rentang terbaru dulu). */
    private static void terapkan(int nomor,List<HasilRentang> daftarhasil,DefaultTableModel tabel,Component induk,
            BiConsumer<Integer,JsonNode> tambahbaris,Consumer<JsonNode> cekskdp){
        Integer terakhir=permintaanterakhir.get(tabel);
        if(terakhir==null||terakhir!=nomor){
            return;
        }
        int no=1;
        JsonNode sepTerbaru=null;
        boolean koneksiputus=false;
        Set<String> noSepTampil=new HashSet<>();
        for(HasilRentang hasil:daftarhasil){
            koneksiputus=koneksiputus||hasil.koneksiputus;
            for(JsonNode sep:hasil.daftarsep){
                if(!noSepTampil.add(sep.path("noSep").asText())){
                    continue;
                }
                tambahbaris.accept(no++,sep);
                if(sepTerbaru==null||sep.path("tglSep").asText().compareTo(sepTerbaru.path("tglSep").asText())>0){
                    sepTerbaru=sep;
                }
            }
        }
        if(!induk.isShowing()){
            return;
        }
        if(koneksiputus){
            JOptionPane.showMessageDialog(induk,"Koneksi ke server BPJS terputus...!");
        }
        if(sepTerbaru!=null){
            cekskdp.accept(sepTerbaru);
        }
    }

    /** Mengambil satu rentang, termasuk lanjutan bila hasil penuh. Berjalan di thread background. */
    private static HasilRentang ambilRentang(ApiBPJS api,String link,String consid,String userkey,String nopeserta,
            LocalDate tglMulai,LocalDate tglAkhir){
        HasilRentang hasil=new HasilRentang();
        LocalDate batasAkhir=tglAkhir;
        try {
            // jika hasil penuh, ambil lanjutan mulai dari tglSep terlama yang sudah didapat
            while(!batasAkhir.isBefore(tglMulai)){
                JsonNode histori=ambilHistoriPelayanan(api,link,consid,userkey,nopeserta,tglMulai,batasAkhir);
                if(histori==null||!histori.isArray()||histori.size()==0){
                    break;
                }
                System.out.println("Riwayat SEP "+tglMulai+" s/d "+batasAkhir+" : "+histori.size()+" data");
                LocalDate tglTerlama=batasAkhir;
                for(JsonNode sep:histori){
                    LocalDate tglSep=LocalDate.parse(sep.path("tglSep").asText());
                    if(tglSep.isBefore(tglTerlama)){
                        tglTerlama=tglSep;
                    }
                    hasil.daftarsep.add(sep);
                }
                if(histori.size()<MAKS_DATA_PER_REQUEST){
                    break;
                }
                // tglTerlama ikut diminta lagi karena bisa ada SEP lain di tanggal yang sama (duplikat disaring saat terapkan)
                batasAkhir=tglTerlama.equals(batasAkhir)?batasAkhir.minusDays(1):tglTerlama;
            }
        } catch (Exception ex) {
            System.out.println("Notifikasi Peserta : "+ex);
            if(ex.toString().contains("UnknownHostException")){
                hasil.koneksiputus=true;
            }
        }
        return hasil;
    }

    private static JsonNode ambilHistoriPelayanan(ApiBPJS api,String link,String consid,String userkey,String nopeserta,
            LocalDate tglMulai,LocalDate tglAkhir) throws Exception {
        HttpHeaders headers=new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.add("X-Cons-ID",consid);
        String utc=String.valueOf(api.GetUTCdatetimeAsString());
        headers.add("X-Timestamp",utc);
        headers.add("X-Signature",api.getHmac(utc));
        headers.add("user_key",userkey);
        String url=link+"/monitoring/HistoriPelayanan/NoKartu/"+nopeserta+"/tglMulai/"+tglMulai+"/tglAkhir/"+tglAkhir;
        JsonNode root=mapper.readTree(api.getRest().exchange(url,HttpMethod.GET,new HttpEntity<String>(headers),String.class).getBody());
        JsonNode metadata=root.path("metaData");
        if(!metadata.path("code").asText().equals("200")){
            System.out.println("Riwayat SEP "+tglMulai+" s/d "+tglAkhir+" : kode "+metadata.path("code").asText()+" - "+metadata.path("message").asText());
            return null;
        }
        return mapper.readTree(api.Decrypt(root.path("response").asText(),utc)).path("histori");
    }
}
