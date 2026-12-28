package modif;

import fungsi.koneksiDB;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;

/**
 * Membatasi pilihan tanggal di kalender sesuai masa berlaku rujukan BPJS (tgl rujukan s/d +89 hari).
 * Dipakai form SEP (Tgl SEP) dan Surat Kontrol/SKDP (Tgl Rencana Kontrol).
 * Batas hanya dipasang bila tanggal yang sedang terisi masih di dalam masa berlaku, supaya tanggal
 * tidak bergeser diam-diam saat rujukan sudah habis (penolakan tetap dari BPJS seperti sebelumnya).
 * Butuh calendar.jar versi 27-12-2026 (setBatasTanggal); di PC dengan jar lama kalender tetap tanpa batas.
 */
public class BatasTanggalRujukan {
    /** Masa berlaku rujukan: tanggal rujukan + 89 hari (sama dengan kolom Masa Berlaku di form SEP). */
    public static final int MASA_BERLAKU_HARI=89;

    private BatasTanggalRujukan(){
    }

    /** Tanggal terakhir rujukan masih berlaku. */
    public static Date akhirMasaBerlaku(Date tglrujukan){
        Calendar c=Calendar.getInstance();
        c.setTime(tglrujukan);
        c.add(Calendar.DAY_OF_MONTH,MASA_BERLAKU_HARI);
        return c.getTime();
    }

    /**
     * Memasang batas min-maks pada kalender. Bila tanggal yang terisi di luar batas, batas dihapus
     * (tidak dipasang) dan hasilnya false.
     */
    public static boolean pasang(widget.Tanggal tanggal,Date min,Date maks){
        Date isi=tanggalTerisi(tanggal);
        if(isi==null||(min!=null&&hari(isi).before(hari(min)))||(maks!=null&&hari(isi).after(hari(maks)))){
            hapus(tanggal);
            return false;
        }
        try {
            tanggal.setBatasTanggal(min,maks);
            return true;
        } catch (LinkageError e) {
            System.out.println("Notifikasi : calendar.jar belum versi terbaru, batas tanggal rujukan tidak dipasang");
            return false;
        }
    }

    /** Menghapus batas tanggal pada kalender. */
    public static void hapus(widget.Tanggal tanggal){
        try {
            tanggal.hapusBatasTanggal();
        } catch (LinkageError e) {
            // calendar.jar lama, memang tidak punya batas
        }
    }

    /**
     * Batas akhir Tgl Rencana Kontrol untuk SKDP dari SEP rawat jalan: tgl rujukan SEP + 89 hari.
     * Null bila tidak berlaku: SEP rawat inap, SEP tanpa rujukan, atau SEP kontrol post ranap
     * (no_rujukan berisi nomor SEP rawat inap).
     */
    public static Date akhirRujukanSep(String nosep){
        Date hasil=null;
        PreparedStatement ps=null;
        ResultSet rs=null;
        try {
            ps=koneksiDB.condb().prepareStatement(
                "select date_add(bridging_sep.tglrujukan,interval "+MASA_BERLAKU_HARI+" day) from bridging_sep "+
                "where bridging_sep.no_sep=? and bridging_sep.jnspelayanan='2' and bridging_sep.no_rujukan<>'' "+
                "and not exists(select 1 from bridging_sep sepranap where sepranap.no_sep=bridging_sep.no_rujukan)");
            ps.setString(1,nosep);
            rs=ps.executeQuery();
            if(rs.next()){
                hasil=rs.getDate(1);
            }
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
        } finally{
            try {
                if(rs!=null){
                    rs.close();
                }
                if(ps!=null){
                    ps.close();
                }
            } catch (Exception e) {
                System.out.println("Notifikasi : "+e);
            }
        }
        return hasil;
    }

    /** Membaca tanggal dari teks kalender (teks bisa berbeda dari getDate() setelah setSelectedItem). */
    public static Date tanggalTerisi(widget.Tanggal tanggal){
        try {
            return new SimpleDateFormat(tanggal.getDisplayFormat()).parse(tanggal.getSelectedItem().toString());
        } catch (Exception e) {
            return null;
        }
    }

    private static Date hari(Date d){
        Calendar c=Calendar.getInstance();
        c.setTime(d);
        c.set(Calendar.HOUR_OF_DAY,0);
        c.set(Calendar.MINUTE,0);
        c.set(Calendar.SECOND,0);
        c.set(Calendar.MILLISECOND,0);
        return c.getTime();
    }
}
