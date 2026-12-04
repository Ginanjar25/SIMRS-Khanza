package modif;

import java.text.DecimalFormat;

/**
 * Cek aturan Apotek Online BPJS untuk obat non racikan: Jumlah Obat = Signa1 x Signa2 x Jumlah Hari (JHO).
 * Bila tidak sesuai, BPJS menolak dengan pesan "Signa atau Jumlah Hari tidak sesuai dengan Jumlah Obat."
 * setelah header resep (sjpresep) terlanjur tersimpan, jadi dicek dulu sebelum Simpan.
 */
public class SignaApotekBPJS {
    private static final DecimalFormat ANGKA=new DecimalFormat("0.##");

    /** Mengembalikan "" bila sesuai, selain itu keterangan beserta saran perbaikannya. */
    public static String cek(String nama,String jml,String signa1,String signa2,String hari){
        double j,s1,s2,h;
        try {
            j=Double.parseDouble(jml.trim());
            s1=Double.parseDouble(signa1.trim());
            s2=Double.parseDouble(signa2.trim());
            h=Double.parseDouble(hari.trim());
        } catch (Exception e) {
            return "- "+nama+" : Jml/Signa/Hari harus berupa angka";
        }
        if(s1<=0||s2<=0||h<=0){
            return "- "+nama+" : Signa dan Hari harus lebih dari 0";
        }
        double kebutuhan=s1*s2*h;
        if(Math.abs(j-kebutuhan)<0.001){
            return "";
        }
        double harisesuai=j/(s1*s2);
        String saran="Jml "+ANGKA.format(kebutuhan);
        if(Math.abs(harisesuai-Math.rint(harisesuai))<0.001){
            saran=saran+" atau Hari "+ANGKA.format(harisesuai);
        }
        return "- "+nama+" : Jml "+ANGKA.format(j)+", signa "+ANGKA.format(s1)+"x"+ANGKA.format(s2)+", "+ANGKA.format(h)+" hari"+
               " (seharusnya "+ANGKA.format(s1)+" x "+ANGKA.format(s2)+" x "+ANGKA.format(h)+" = "+ANGKA.format(kebutuhan)+"). Ubah "+saran;
    }
}
