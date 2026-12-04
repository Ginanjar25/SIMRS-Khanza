package modif;

/**
 * Format IDUSERSJP untuk Apotek Online BPJS (sjpresep/v3/insert): "RSPW" + kode user login,
 * contoh user 487 menjadi RSPW487 (sama dengan penanda user di trackerjson).
 * Kode yang sudah berawalan RSPW (mis. bridging_sep.user = RSPWUJI) dikirim apa adanya.
 */
public class IdUserApotekBPJS {
    public static final String AWALAN="RSPW";

    public static String format(String kodeuser){
        String kode=kodeuser==null?"":kodeuser.trim();
        return kode.toUpperCase().startsWith(AWALAN)?kode:AWALAN+kode;
    }
}
