package modif;

import fungsi.akses;
import fungsi.koneksiDB;
import fungsi.sekuel;
import inventory.riwayatobat;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import keuangan.Jurnal;

/**
 * Menghapus piutang obat kronis BPJS milik sebuah resep saat resep dihapus di Daftar Resep (DlgResepObat).
 * Stok dan batch dikembalikan dan jurnal PIUTANG OBAT KRONIS dibalik. Status resep (belum tervalidasi)
 * diatur oleh pemanggil, karena obat poli dihapus sesudahnya dan masih membaca tanggal/jam resep.
 * Nota piutang dari DlgCariObatKronis: resep biasa = No. Rawat (bisa dipakai beberapa resep satu kunjungan),
 * resep iterasi = No. Resep. Bagian tiap resep dicatat di side_db.resep_obat_kronis, sehingga yang dikurangi
 * hanya obat resep tersebut; piutang dihapus bila isinya habis.
 * Resep lama (sebelum tabel itu ada) dihapus utuh, kecuali notanya dipakai resep lain (lewat menu Data Piutang).
 */
public class HapusPiutangKronis {
    private static final double SELISIH=0.0001;
    private final Connection koneksi=koneksiDB.condb();
    private final sekuel Sequel=new sekuel();
    private final riwayatobat Trackobat=new riwayatobat();
    private final Jurnal jur=new Jurnal();
    private PreparedStatement ps;
    private ResultSet rs;
    private String aktifkanbatch="no",kdbangsal="",keterangan="";
    private boolean gagal=false;

    /**
     * Alasan piutang kronis resep tidak bisa dihapus otomatis (resep lama yang notanya dipakai resep lain), kosong bila bisa.
     * Dipanggil sebelum menghapus agar resep tidak terhapus sebagian.
     */
    public String cekTidakBisa(String noresep){
        if(!bagianResep(noresep).isEmpty()){
            return "";
        }
        String[] lama=notaLama(noresep);
        if(lama==null||!lama[0].equals(lama[1])){
            return "";
        }
        int resepLain=lama[2].equals("1")?
            Sequel.cariInteger("select count(resep_obat_detail.no_resep) from side_db.resep_obat_detail where resep_obat_detail.nota_piutang=? and resep_obat_detail.no_resep<>?",lama[0],noresep):
            Sequel.cariInteger("select count(resep_obat.no_resep) from resep_obat where resep_obat.no_rawat=? and resep_obat.no_resep<>? and resep_obat.tgl_perawatan<>'0000-00-00'",lama[1],noresep);
        if(resepLain>0){
            return "Piutang obat kronis nota "+lama[0]+" dipakai juga oleh resep lain pada kunjungan ini,\n"+
                   "sehingga tidak bisa dihapus otomatis. Batalkan obat kronisnya lewat menu Data Piutang terlebih dahulu.";
        }
        return "";
    }

    /**
     * Hapus piutang kronis resep. Mengembalikan pesan untuk petugas, kosong bila resep tidak punya piutang kronis.
     * Periksa {@link #isGagal()} sesudahnya.
     * @param aktifkanbatch nilai AKTIFKANBATCHOBAT ("yes"/"no")
     */
    public String hapus(String noresep,String aktifkanbatch){
        this.aktifkanbatch=aktifkanbatch==null?"no":aktifkanbatch;
        gagal=false;
        List<String[]> bagian=bagianResep(noresep);
        if(!bagian.isEmpty()){
            return hapusBagian(noresep,bagian);
        }
        String tidakbisa=cekTidakBisa(noresep);
        if(!tidakbisa.equals("")){
            gagal=true;
            return tidakbisa;
        }
        return hapusUtuh(noresep);
    }

    /** true bila piutang kronis gagal/tidak boleh dihapus, sehingga resep juga jangan dihapus. */
    public boolean isGagal(){
        return gagal;
    }

    /** Baris side_db.resep_obat_kronis resep: {nota, kode, batch, faktur, jumlah, total}. Kosong bila tabel belum ada. */
    private List<String[]> bagianResep(String noresep){
        List<String[]> daftar=new ArrayList<>();
        try {
            ps=koneksi.prepareStatement("select nota_piutang,kode_brng,no_batch,no_faktur,jumlah,total from side_db.resep_obat_kronis where no_resep=?");
            ps.setString(1,noresep);
            rs=ps.executeQuery();
            while(rs.next()){
                daftar.add(new String[]{rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6)});
            }
        } catch (Exception e) {
            System.out.println("Notifikasi Hapus Piutang Kronis : "+e);
        } finally{
            tutup();
        }
        return daftar;
    }

    /** Kurangi piutang sebesar bagian resep ini saja. */
    private String hapusBagian(String noresep,List<String[]> bagian){
        String nota=bagian.get(0)[0];
        if(Sequel.cariInteger("select count(piutang.nota_piutang) from piutang where piutang.nota_piutang=?",nota)==0){
            // piutang sudah dibatalkan lewat Data Piutang: cukup bersihkan catatan resep
            jalankan("delete from side_db.resep_obat_kronis where no_resep=?",noresep);
            return "";
        }
        siapkan(nota);
        boolean sukses=true;
        double total=0;
        Sequel.AutoComitFalse();
        for(String[] b:bagian){
            double jumlah=Double.parseDouble(b[4]),subtotal=Double.parseDouble(b[5]);
            if(!kurangiDetail(nota,b[1],b[2],b[3],jumlah,subtotal)){
                sukses=false;
                break;
            }
            kembalikanStok(b[1],jumlah,b[2],b[3]);
            total=total+subtotal;
        }
        if(sukses){
            sukses=balikJurnal(nota,noresep,total)&&
                   jalankan("update piutang set sisapiutang=sisapiutang-? where nota_piutang=?",""+total,nota);
        }
        if(sukses&&Sequel.cariInteger("select count(detailpiutang.nota_piutang) from detailpiutang where detailpiutang.nota_piutang=?",nota)==0){
            sukses=jalankan("delete from piutang where nota_piutang=?",nota);
        }
        if(!selesai(sukses)){
            gagal=true;
            return "Obat kronis resep ini (piutang nota "+nota+") GAGAL dihapus, resep tidak dihapus.\nPeriksa piutangnya di menu Data Piutang.";
        }
        jalankan("delete from side_db.resep_obat_kronis where no_resep=?",noresep);
        jalankan("update side_db.resep_obat_detail set nota_piutang=null where no_resep=?",noresep);
        return "Obat kronis resep ini dihapus dari piutang nota "+nota+" dan stoknya dikembalikan.";
    }

    /**
     * Kurangi detailpiutang (nota, kode, batch, faktur) sebesar jumlah/subtotal. Baris yang cocok bisa lebih dari satu
     * (tabel tanpa unique key), jadi dihapus semua lalu sisanya disimpan kembali dalam satu baris.
     */
    private boolean kurangiDetail(String nota,String kode,String batch,String faktur,double jumlah,double subtotal){
        String[] contoh=null;
        double ada=0,adasubtotal=0,adatotal=0;
        try {
            ps=koneksi.prepareStatement("select kode_sat,h_jual,h_beli,jumlah,subtotal,total,aturan_pakai from detailpiutang where nota_piutang=? and kode_brng=? and no_batch=? and no_faktur=?");
            ps.setString(1,nota);
            ps.setString(2,kode);
            ps.setString(3,batch);
            ps.setString(4,faktur);
            rs=ps.executeQuery();
            while(rs.next()){
                if(contoh==null){
                    contoh=new String[]{rs.getString("kode_sat"),rs.getString("h_jual"),rs.getString("h_beli"),rs.getString("aturan_pakai")};
                }
                ada=ada+rs.getDouble("jumlah");
                adasubtotal=adasubtotal+rs.getDouble("subtotal");
                adatotal=adatotal+rs.getDouble("total");
            }
        } catch (Exception e) {
            System.out.println("Notifikasi Hapus Piutang Kronis : "+e);
            return false;
        } finally{
            tutup();
        }
        if(contoh==null||ada<jumlah-SELISIH){
            // obat di piutang sudah diubah/dibatalkan sebagian di luar resep ini
            System.out.println("Notifikasi Hapus Piutang Kronis : detail "+nota+" "+kode+" tidak cukup ("+ada+" < "+jumlah+")");
            return false;
        }
        if(!jalankan("delete from detailpiutang where nota_piutang=? and kode_brng=? and no_batch=? and no_faktur=?",nota,kode,batch,faktur)){
            return false;
        }
        double sisa=ada-jumlah;
        if(sisa<=SELISIH){
            return true;
        }
        return jalankan("insert into detailpiutang(nota_piutang,kode_brng,kode_sat,h_jual,h_beli,jumlah,subtotal,dis,bsr_dis,total,no_batch,no_faktur,aturan_pakai) values(?,?,?,?,?,?,?,?,?,?,?,?,?)",
            nota,kode,contoh[0],contoh[1],contoh[2],""+sisa,""+(adasubtotal-subtotal),"0","0",""+(adatotal-subtotal),batch,faktur,contoh[3]);
    }

    /**
     * Nota piutang kronis resep lama (tanpa catatan side_db.resep_obat_kronis): {nota, no rawat, "1" bila nota tercatat
     * di resep_obat_detail}. null bila resep tidak punya piutang kronis.
     */
    private String[] notaLama(String noresep){
        String norawat=kosongkan(Sequel.cariIsi("select resep_obat.no_rawat from resep_obat where resep_obat.no_resep=?",noresep));
        // nota_piutang bisa NULL (resep tanpa obat kronis)
        String nota=kosongkan(Sequel.cariIsi("select resep_obat_detail.nota_piutang from side_db.resep_obat_detail where resep_obat_detail.no_resep=? and resep_obat_detail.is_karyawan='0'",noresep));
        boolean tercatat=!nota.equals("");
        if(!tercatat){
            // resep yang divalidasi sebelum nota_piutang dicatat di resep_obat_detail
            if(Sequel.cariInteger("select count(piutang.nota_piutang) from piutang where piutang.nota_piutang=? and piutang.catatan='Iterasi Obat Kronis BPJS'",noresep)>0){
                nota=noresep;
            }else if(!norawat.equals("")&&Sequel.cariInteger("select count(piutang.nota_piutang) from piutang where piutang.nota_piutang=? and piutang.catatan='' and piutang.jns_jual='Jual Bebas'",norawat)>0){
                nota=norawat;
            }
        }
        if(nota.equals("")||Sequel.cariInteger("select count(piutang.nota_piutang) from piutang where piutang.nota_piutang=?",nota)==0){
            return null;
        }
        return new String[]{nota,norawat,tercatat?"1":"0"};
    }

    /** Resep lama: hapus seluruh piutang (pemanggil sudah memastikan notanya hanya milik resep ini). */
    private String hapusUtuh(String noresep){
        String[] lama=notaLama(noresep);
        if(lama==null){
            return "";
        }
        String nota=lama[0];
        siapkan(nota);
        boolean sukses=true;
        double total=0;
        Sequel.AutoComitFalse();
        try {
            ps=koneksi.prepareStatement("select detailpiutang.kode_brng,detailpiutang.jumlah,detailpiutang.total,detailpiutang.no_batch,detailpiutang.no_faktur from detailpiutang where detailpiutang.nota_piutang=?");
            ps.setString(1,nota);
            rs=ps.executeQuery();
            while(rs.next()){
                total=total+rs.getDouble("total");
                kembalikanStok(rs.getString("kode_brng"),rs.getDouble("jumlah"),rs.getString("no_batch"),rs.getString("no_faktur"));
            }
        } catch (Exception e) {
            sukses=false;
            System.out.println("Notifikasi Hapus Piutang Kronis : "+e);
        } finally{
            tutup();
        }
        if(sukses){
            sukses=balikJurnal(nota,noresep,total)&&
                   jalankan("delete from detailpiutang where nota_piutang=?",nota)&&
                   jalankan("delete from piutang where nota_piutang=?",nota);
        }
        if(!selesai(sukses)){
            gagal=true;
            return "Piutang obat kronis nota "+nota+" GAGAL dihapus, resep tidak dihapus.\nPeriksa piutangnya di menu Data Piutang.";
        }
        // di luar transaksi: tabel side_db boleh belum ada di server
        jalankan("update side_db.resep_obat_detail set nota_piutang=null where nota_piutang=?",nota);
        return "Piutang obat kronis nota "+nota+" ikut dihapus dan stoknya dikembalikan.";
    }

    private static String kosongkan(String nilai){
        return nilai==null?"":nilai;
    }

    private void siapkan(String nota){
        kdbangsal=Sequel.cariIsi("select piutang.kd_bangsal from piutang where piutang.nota_piutang=?",nota);
        keterangan=nota+" "+Sequel.cariIsi("select concat(piutang.no_rkm_medis,' ',piutang.nm_pasien) from piutang where piutang.nota_piutang=?",nota);
    }

    /** Kebalikan pengurangan stok di DlgCariObatKronis.simpanPiutangKronis. */
    private void kembalikanStok(String kode,double jumlah,String batch,String faktur){
        if(aktifkanbatch.equals("yes")){
            Sequel.mengedit("data_batch","no_batch=? and kode_brng=? and no_faktur=?","sisa=sisa+?",4,new String[]{
                ""+jumlah,batch,kode,faktur
            });
            Trackobat.catatRiwayat(kode,jumlah,0,"Piutang",akses.getkode(),kdbangsal,"Hapus",batch,faktur,keterangan);
            Sequel.menyimpan("gudangbarang","'"+kode+"','"+kdbangsal+"','"+jumlah+"','"+batch+"','"+faktur+"'",
                "stok=stok+'"+jumlah+"'","kode_brng='"+kode+"' and kd_bangsal='"+kdbangsal+"' and no_batch='"+batch+"' and no_faktur='"+faktur+"'");
        }else{
            Trackobat.catatRiwayat(kode,jumlah,0,"Piutang",akses.getkode(),kdbangsal,"Hapus","","",keterangan);
            Sequel.menyimpan("gudangbarang","'"+kode+"','"+kdbangsal+"','"+jumlah+"','',''",
                "stok=stok+'"+jumlah+"'","kode_brng='"+kode+"' and kd_bangsal='"+kdbangsal+"' and no_batch='' and no_faktur=''");
        }
    }

    /** Kebalikan jurnal PIUTANG OBAT KRONIS BPJS. */
    private boolean balikJurnal(String nota,String noresep,double total){
        if(total<=0){
            return true;
        }
        Sequel.queryu("delete from tampjurnal");
        Sequel.menyimpan("tampjurnal","'"+Sequel.cariIsi("select set_akun.Kontra_Piutang_Obat from set_akun")+"','PERSEDIAAN','"+total+"','0'","Rekening");
        Sequel.menyimpan("tampjurnal","'"+Sequel.cariIsi("select set_akun.Piutang_Obat from set_akun")+"','PIUTANG OBAT','0','"+total+"'","Rekening");
        return jur.simpanJurnal(nota,"U","BATAL PIUTANG OBAT KRONIS BPJS RESEP "+noresep+" PASIEN "+keterangan.substring(nota.length()+1)+", OLEH "+akses.getkode());
    }

    private boolean selesai(boolean sukses){
        if(sukses){
            Sequel.Commit();
        }else{
            Sequel.RollBack();
        }
        Sequel.AutoComitTrue();
        return sukses;
    }

    private boolean jalankan(String sql,String... nilai){
        PreparedStatement psjalan=null;
        try {
            psjalan=koneksi.prepareStatement(sql);
            for(int i=0;i<nilai.length;i++){
                psjalan.setString(i+1,nilai[i]);
            }
            psjalan.executeUpdate();
            return true;
        } catch (Exception e) {
            System.out.println("Notifikasi Hapus Piutang Kronis : "+e);
            return false;
        } finally{
            if(psjalan!=null){
                try {
                    psjalan.close();
                } catch (Exception e) {
                }
            }
        }
    }

    private void tutup(){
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
}
