package modif;

/**
 * Format tanggal resep Apotek Online BPJS (sjpresep/v3/insert): TGLSJP, TGLRSP, TGLPELRSP.
 * - Obat Kemoterapi: BPJS memeriksa TGLRSP <= tanggal pulang SEP (tglplgsep) dan TGLPELRSP <= tanggal hari ini,
 *   padahal pembandingnya hanya berisi tanggal (dibaca jam 00:00:00), sehingga tanggal yang memakai jam selalu ditolak.
 * - Resep iterasi kronis (Iterasi Ke N): BPJS mensyaratkan TGLPELRSP sama dengan TGLRSP dan menolak walau isinya
 *   sudah sama persis bila memakai jam, jadi keduanya dikirim tanggal saja.
 * Pada kedua kasus jam dikirim 00:00:00, selain itu tanggal dikirim apa adanya.
 */
public class TglResepApotekBPJS {
    public static final String KEMOTERAPI="3";

    public static String format(String tanggal,String kdjenisobat){
        return format(tanggal,kdjenisobat,false);
    }

    /** @param resepiterasi true bila resep ini resep iterasi (permintaan_resep_iterasi_bpjs) */
    public static String format(String tanggal,String kdjenisobat,boolean resepiterasi){
        String tgl=tanggal==null?"":tanggal.trim();
        if((KEMOTERAPI.equals(kdjenisobat)||resepiterasi)&&tgl.length()>=10){
            return tgl.substring(0,10)+" 00:00:00";
        }
        return tgl;
    }
}
