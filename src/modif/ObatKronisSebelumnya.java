package modif;

import fungsi.koneksiDB;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Peringatan peresepan dokter pasien BPJS rawat jalan: pasien sudah mendapat obat kronis (paket 30 hari) pada
 * kunjungan/pengambilan sebelumnya yang masa obatnya belum habis. Obat kronis hanya untuk poli rawat jalan selain IGD,
 * baik kunjungan yang sedang diresepkan maupun kunjungan asal obat kronis.
 *
 * Obat kronis disimpan sebagai piutang:
 * - validasi resep biasa (DlgCariObatKronis): nota_piutang = no_rawat kunjungan BPJS Ralan;
 * - resep iterasi (DlgCariObatKronis): nota_piutang = no_resep iterasi, catatan "Iterasi Obat Kronis BPJS";
 * - Apotek Online BPJS bila JADIKANPIUTANGAPOTEKBPJS=yes (ApotekBPJSInputResepObat): nota_piutang = no_sep_apotek,
 *   catatan "Obat Apotek BPJS", resepnya di bridging_resep_apotek_bpjs.no_resep.
 * Masa obat dihitung {@link ResepIterasiBPJS#HARI_OBAT} hari sejak tgl_piutang (tanggal validasi farmasi).
 * Dokter: dokter resep (iterasi/Apotek Online) atau dokter kunjungan; poli: poli kunjungan asal.
 *
 * Dimuat sekali per form ({@link #muat(String, String)}), lalu {@link #peringatan(Set, Set)} dipanggil tiap jumlah obat diinput.
 */
public final class ObatKronisSebelumnya {
    /** Poli IGD: obat kronis hanya untuk poli rawat jalan selain IGD (status_lanjut IGD di Khanza juga "Ralan"). */
    private static final String POLI_IGD="('IGDK','IGD')";
    private static final String SQL=
        "select date_format(p.tgl_piutang,'%d-%m-%Y') as tgl,date_format(date_add(p.tgl_piutang,interval "+ResepIterasiBPJS.HARI_OBAT+" day),'%d-%m-%Y') as habis,"+
        "p.nota_piutang,ifnull(rk.no_rawat,'') as no_rawat,ifnull(d.nm_dokter,'-') as nm_dokter,ifnull(pl.nm_poli,'-') as nm_poli,"+
        "dp.kode_brng,b.nama_brng,dp.jumlah,dp.kode_sat,dp.aturan_pakai "+
        "from piutang p inner join detailpiutang dp on dp.nota_piutang=p.nota_piutang "+
        "inner join databarang b on b.kode_brng=dp.kode_brng "+
        "left join reg_periksa r1 on r1.no_rawat=p.nota_piutang "+
        "left join resep_obat ro1 on ro1.no_resep=p.nota_piutang "+
        "left join bridging_resep_apotek_bpjs ba on ba.no_sep_apotek=p.nota_piutang "+
        "left join resep_obat ro2 on ro2.no_resep=ba.no_resep "+
        "left join reg_periksa rk on rk.no_rawat=coalesce(r1.no_rawat,ro1.no_rawat,ro2.no_rawat) "+
        "left join dokter d on d.kd_dokter=coalesce(ro1.kd_dokter,ro2.kd_dokter,r1.kd_dokter) "+
        "left join poliklinik pl on pl.kd_poli=rk.kd_poli "+
        "where p.no_rkm_medis=? and p.nota_piutang<>? and ifnull(rk.no_rawat,'')<>? "+
        "and p.tgl_piutang>date_sub(?,interval "+ResepIterasiBPJS.HARI_OBAT+" day) and p.tgl_piutang<=? "+
        "and (p.catatan in ('Iterasi Obat Kronis BPJS','Obat Apotek BPJS') or (r1.kd_pj='BPJ' and r1.status_lanjut='Ralan')) "+
        "and ifnull(rk.kd_poli,'') not in "+POLI_IGD+" "+
        "order by p.tgl_piutang desc,p.nota_piutang,b.nama_brng";

    /** Satu obat kronis: kode, nama, jumlah+satuan, aturan pakai, tgl, habis, dokter, poli, no_rawat, nota. */
    private final List<String[]> daftar=new ArrayList<>();
    private final Set<String> sudahDiperingatkan=new HashSet<>();
    private boolean umumSudah=false;

    private ObatKronisSebelumnya(){}

    /**
     * Memuat obat kronis yang masih berlaku untuk pasien kunjungan norawat.
     * @param norawat No. Rawat kunjungan yang sedang diresepkan (obat kronis kunjungan ini tidak dihitung)
     * @param tglresep tanggal peresepan yyyy-MM-dd
     */
    public static ObatKronisSebelumnya muat(String norawat,String tglresep){
        ObatKronisSebelumnya hasil=new ObatKronisSebelumnya();
        PreparedStatement ps=null;
        ResultSet rs=null;
        try {
            // kunjungan yang sedang diresepkan dari IGD tidak dicek
            ps=koneksiDB.condb().prepareStatement("select reg_periksa.no_rkm_medis from reg_periksa where reg_periksa.no_rawat=? and reg_periksa.kd_poli not in "+POLI_IGD);
            ps.setString(1,norawat);
            rs=ps.executeQuery();
            String norm=rs.next()?rs.getString(1):"";
            rs.close();
            ps.close();
            if(norm==null||norm.equals("")){
                return hasil;
            }

            ps=koneksiDB.condb().prepareStatement(SQL);
            ps.setString(1,norm);
            ps.setString(2,norawat);
            ps.setString(3,norawat);
            ps.setString(4,tglresep);
            ps.setString(5,tglresep);
            rs=ps.executeQuery();
            while(rs.next()){
                hasil.daftar.add(new String[]{
                    rs.getString("kode_brng"),rs.getString("nama_brng"),angka(rs.getDouble("jumlah"))+" "+rs.getString("kode_sat"),
                    rs.getString("aturan_pakai"),rs.getString("tgl"),rs.getString("habis"),rs.getString("nm_dokter"),
                    rs.getString("nm_poli"),rs.getString("no_rawat"),rs.getString("nota_piutang")
                });
            }
        } catch (Exception e) {
            System.out.println("Notifikasi Obat Kronis Sebelumnya : "+e);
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

    /**
     * Pesan peringatan setelah jumlah obat diinput. Muncul pertama kali obat apa pun diinput (pasien punya obat kronis
     * yang masih berlaku), lalu setiap kali obat kronis yang belum diperingatkan diinput.
     * @param kodebaru kode barang yang jumlahnya baru diinput
     * @param kodediresepkan seluruh kode barang di resep saat ini, untuk menandai obat yang diresepkan lagi
     * @return "" bila tidak perlu peringatan, selain itu pesan peringatan
     */
    public String peringatan(Set<String> kodebaru,Set<String> kodediresepkan){
        if(daftar.isEmpty()){
            return "";
        }
        // obat yang diinput sudah ditandai "ada di resep ini" di daftar, jadi tidak ditulis terpisah
        boolean adabaru=false;
        for(String[] obat:daftar){
            if(kodebaru.contains(obat[0])&&!sudahDiperingatkan.contains(obat[0])){
                sudahDiperingatkan.add(obat[0]);
                adabaru=true;
            }
        }
        if(!adabaru&&umumSudah){
            return "";
        }
        umumSudah=true;

        // HTML agar kolom rapi (font dialog tidak sama lebar)
        StringBuilder pesan=new StringBuilder("<html><body style='width:400px'>"+
            "<font size='4' color='#B00000'><b>PASIEN SUDAH MENDAPATKAN OBAT KRONIS "+ResepIterasiBPJS.HARI_OBAT+" HARI</b></font><br>"+
            "pada periksa sebelumnya dan masa obatnya belum habis.<br>");
        String notasebelum="";
        for(String[] obat:daftar){
            if(!obat[9].equals(notasebelum)){
                if(!notasebelum.equals("")){
                    pesan.append("</td></tr></table>");
                }
                notasebelum=obat[9];
                pesan.append("<br><table cellpadding='1' cellspacing='0' width='100%' style='border:1px solid #C8C8C8'>")
                     .append("<tr bgcolor='#EEF3FA'><td colspan='3'><b>Diberikan ").append(obat[4]).append("</b> &nbsp;&middot;&nbsp; obat habis <b>").append(obat[5]).append("</b></td></tr>")
                     .append(baris("Dokter",html(obat[6])))
                     .append(baris("Poli",html(obat[7])))
                     .append("<tr><td valign='top'>Obat</td><td valign='top'>:</td><td>");
            }else{
                pesan.append("<br>");
            }
            pesan.append("&bull; ").append(html(obat[1])).append(" &nbsp;<b>").append(html(obat[2])).append("</b>")
                 .append(obat[3]==null||obat[3].equals("")?"":" ("+html(obat[3])+")")
                 .append(kodediresepkan.contains(obat[0])?" &nbsp;<font color='#B00000'><b>&larr; ada di resep ini</b></font>":"");
        }
        pesan.append("</td></tr></table>");
        return pesan.append("<br>Mohon periksa kembali sebelum memberikan obat kronis.</body></html>").toString();
    }

    private static String baris(String label,String isi){
        return "<tr><td width='70' valign='top'>"+label+"</td><td width='8' valign='top'>:</td><td>"+isi+"</td></tr>";
    }

    private static String html(String teks){
        return teks==null?"":teks.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");
    }

    private static String angka(double nilai){
        return nilai==Math.floor(nilai)?String.valueOf((long)nilai):String.valueOf(nilai);
    }
}
