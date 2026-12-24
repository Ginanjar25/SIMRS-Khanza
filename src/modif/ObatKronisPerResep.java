package modif;

import fungsi.koneksiDB;
import fungsi.sekuel;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

/**
 * Obat kronis BPJS milik satu resep, untuk Daftar Resep (detail resep, peringatan hapus, cetak aturan pakai).
 * Resep yang divalidasi setelah ada side_db.resep_obat_kronis dibaca dari tabel itu (tepat per resep);
 * resep lama memakai pencocokan ObatKronisResep (nota piutang No. Rawat / No. Resep iterasi).
 */
public final class ObatKronisPerResep {
    private static final sekuel Sequel=new sekuel();

    private ObatKronisPerResep(){}

    /**
     * Tabel turunan (kode_brng, jumlah, total, aturan_pakai) obat kronis resep, untuk dipakai di FROM/JOIN.
     * Nilai resep dan rawat sudah ditulis di dalam SQL (di-escape), jadi bisa dipakai di Valid.MyReportqry.
     */
    public static String sumber(String noresep,String norawat){
        if(adaCatatan(noresep)){
            return "(select resep_obat_kronis.kode_brng,sum(resep_obat_kronis.jumlah) as jumlah,sum(resep_obat_kronis.total) as total,"+
                "(select max(detailpiutang.aturan_pakai) from detailpiutang where detailpiutang.nota_piutang=resep_obat_kronis.nota_piutang "+
                "and detailpiutang.kode_brng=resep_obat_kronis.kode_brng) as aturan_pakai "+
                "from side_db.resep_obat_kronis where resep_obat_kronis.no_resep="+teks(noresep)+" group by resep_obat_kronis.kode_brng,resep_obat_kronis.nota_piutang)";
        }
        String sql="(select detailpiutang.kode_brng,sum(detailpiutang.jumlah) as jumlah,sum(detailpiutang.total) as total,"+
            "max(detailpiutang.aturan_pakai) as aturan_pakai from detailpiutang "+ObatKronisResep.WHERE+"group by detailpiutang.kode_brng)";
        String[] nilai={ResepIterasiBPJS.isIterasi(noresep)?noresep:norawat,noresep,noresep,noresep,norawat,norawat,norawat};
        StringBuilder hasil=new StringBuilder();
        int n=0;
        for(char c:sql.toCharArray()){
            if(c=='?'&&n<nilai.length){
                hasil.append(teks(nilai[n++]));
            }else{
                hasil.append(c);
            }
        }
        return hasil.toString();
    }

    /** Daftar obat kronis resep: {kode, nama, jumlah, satuan, aturan pakai, total}. */
    public static List<String[]> daftar(String noresep,String norawat){
        List<String[]> hasil=new ArrayList<>();
        if(noresep==null||noresep.equals("")){
            return hasil;
        }
        Connection koneksi=koneksiDB.condb();
        PreparedStatement ps=null;
        ResultSet rs=null;
        try {
            ps=koneksi.prepareStatement(
                "select kronis.kode_brng,databarang.nama_brng,kronis.jumlah,kodesatuan.satuan,kronis.aturan_pakai,kronis.total from "+sumber(noresep,norawat)+" as kronis "+
                "inner join databarang on databarang.kode_brng=kronis.kode_brng inner join kodesatuan on kodesatuan.kode_sat=databarang.kode_sat "+
                "where kronis.jumlah>0 order by databarang.nama_brng");
            rs=ps.executeQuery();
            while(rs.next()){
                hasil.add(new String[]{rs.getString(1),rs.getString(2),angka(rs.getDouble(3)),rs.getString(4),rs.getString(5)==null?"":rs.getString(5),""+rs.getDouble(6)});
            }
        } catch (Exception e) {
            System.out.println("Notifikasi Obat Kronis Resep : "+e);
        } finally{
            try {
                if(rs!=null){
                    rs.close();
                }
                if(ps!=null){
                    ps.close();
                }
            } catch (Exception e) {
            }
        }
        return hasil;
    }

    /** Resep sudah tercatat di side_db.resep_obat_kronis (false bila tabel belum ada di server). */
    private static boolean adaCatatan(String noresep){
        return Sequel.cariInteger("select count(resep_obat_kronis.no_resep) from side_db.resep_obat_kronis where resep_obat_kronis.no_resep=?",noresep)>0;
    }

    private static String teks(String nilai){
        return "'"+(nilai==null?"":nilai.replace("\\","\\\\").replace("'","''"))+"'";
    }

    /** Jumlah tanpa ".0" bila bulat. */
    public static String angka(double nilai){
        return nilai==Math.rint(nilai)?String.valueOf((long)nilai):String.valueOf(nilai);
    }
}
