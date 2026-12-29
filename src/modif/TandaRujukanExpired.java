package modif;

import fungsi.akses;
import fungsi.koneksiDB;
import fungsi.validasi;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import javax.swing.JOptionPane;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Tombol chip di sebelah Tanggal Kontrol (form Surat Kontrol BPJS, komponen BtnRujukanExpired di .form) untuk
 * menandai rujukan SEP sudah expired secara manual. Tanda disimpan di bridging_surat_kontrol_exp (sama dengan
 * catatan otomatis saat BPJS menjawab "Surat Rujukan ini Masa Berlaku Habis"), sehingga Kasir Ralan menampilkan
 * status "Rujukan Habis". Bila SEP sudah ditandai, chip merah berkedip dan diklik untuk membatalkan tanda.
 */
public class TandaRujukanExpired {
    private static final String KETERANGAN="Surat Rujukan ini Masa Berlaku Habis (ditandai manual)";

    private final TombolChip tombol;
    private final widget.TextBox nosep,kddokter,nmdokter,kdpoli,nmpoli;
    private final widget.Tanggal tanggalkontrol;
    private final validasi Valid=new validasi();

    private TandaRujukanExpired(TombolChip tombol,widget.TextBox nosep,widget.Tanggal tanggalkontrol,widget.TextBox kddokter,
            widget.TextBox nmdokter,widget.TextBox kdpoli,widget.TextBox nmpoli){
        this.tombol=tombol;
        this.nosep=nosep;
        this.tanggalkontrol=tanggalkontrol;
        this.kddokter=kddokter;
        this.nmdokter=nmdokter;
        this.kdpoli=kdpoli;
        this.nmpoli=nmpoli;
    }

    /** Menghubungkan chip dari .form dengan aksi tandai/batalkan; tampilan mengikuti No.SEP yang sedang diisi. */
    public static void pasang(TombolChip tombol,widget.TextBox nosep,widget.Tanggal tanggalkontrol,widget.TextBox kddokter,
            widget.TextBox nmdokter,widget.TextBox kdpoli,widget.TextBox nmpoli){
        final TandaRujukanExpired tanda=new TandaRujukanExpired(tombol,nosep,tanggalkontrol,kddokter,nmdokter,kdpoli,nmpoli);
        tombol.addActionListener(e->tanda.ubahTanda());
        nosep.getDocument().addDocumentListener(new DocumentListener(){
            @Override public void insertUpdate(DocumentEvent e){tanda.perbaruiTampilan();}
            @Override public void removeUpdate(DocumentEvent e){tanda.perbaruiTampilan();}
            @Override public void changedUpdate(DocumentEvent e){tanda.perbaruiTampilan();}
        });
        tanda.perbaruiTampilan();
    }

    /** Keterangan tanda "dd-mm-yyyy hh:mm oleh user, keterangan", kosong bila SEP belum ditandai. */
    public static String info(String nosep){
        String hasil="";
        if(nosep==null||nosep.trim().equals("")){
            return hasil;
        }
        PreparedStatement ps=null;
        ResultSet rs=null;
        try {
            ps=koneksiDB.condb().prepareStatement(
                "select concat(ifnull(date_format(bridging_surat_kontrol_exp.created_at,'%d-%m-%Y %H:%i'),'-'),' oleh ',"+
                "ifnull(bridging_surat_kontrol_exp.user,'-'),'\n',ifnull(bridging_surat_kontrol_exp.keterangan,'')) "+
                "from bridging_surat_kontrol_exp where bridging_surat_kontrol_exp.no_sep=?");
            ps.setString(1,nosep.trim());
            rs=ps.executeQuery();
            if(rs.next()){
                hasil=rs.getString(1);
            }
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
        } finally{
            if(rs!=null){
                try { rs.close(); } catch (Exception e) {}
            }
            if(ps!=null){
                try { ps.close(); } catch (Exception e) {}
            }
        }
        return hasil;
    }

    private void perbaruiTampilan(){
        if(nosep.getText().trim().equals("")){
            tombol.setEnabled(false);
            tombol.setWarna(TombolChip.ABU);
            tombol.setBerdenyut(false);
            tombol.setText("Tandai Exp");
            tombol.setToolTipText("Pilih data SEP terlebih dahulu");
        }else if(info(nosep.getText()).equals("")){
            tombol.setEnabled(true);
            tombol.setWarna(TombolChip.KUNING);
            tombol.setBerdenyut(false);
            tombol.setText("Tandai Exp");
            tombol.setToolTipText("Tandai rujukan SEP ini expired (Masa Berlaku Habis)");
        }else{
            tombol.setEnabled(true);
            tombol.setWarna(TombolChip.MERAH);
            tombol.setBerdenyut(true);
            tombol.setText("Rujukan Exp");
            tombol.setToolTipText("Rujukan SEP ini sudah ditandai expired, klik untuk melihat/membatalkan tanda");
        }
    }

    private void ubahTanda(){
        String sep=nosep.getText().trim();
        if(sep.equals("")){
            JOptionPane.showMessageDialog(null,"Silahkan pilih data SEP terlebih dahulu...!!");
            return;
        }
        String keterangan=info(sep);
        if(!keterangan.equals("")){
            if(JOptionPane.showConfirmDialog(null,"Rujukan SEP "+sep+" sudah ditandai expired :\n"+keterangan+
                    "\n\nBatalkan tanda rujukan expired ?","Konfirmasi",JOptionPane.YES_NO_OPTION)==JOptionPane.YES_OPTION){
                if(jalankan("delete from bridging_surat_kontrol_exp where no_sep=?",sep)){
                    System.out.println("Notifikasi : tanda rujukan expired SEP "+sep+" dibatalkan oleh "+akses.getkode());
                }else{
                    JOptionPane.showMessageDialog(null,"Gagal membatalkan tanda rujukan expired...!!");
                }
            }
        }else{
            JTextField isian=new JTextField(KETERANGAN,40);
            if(JOptionPane.showConfirmDialog(null,new Object[]{"Tandai rujukan SEP "+sep+" sudah expired ?","Keterangan :",isian},
                    "Tandai Rujukan Expired",JOptionPane.OK_CANCEL_OPTION)==JOptionPane.OK_OPTION){
                String isi=isian.getText().trim().equals("")?KETERANGAN:isian.getText().trim();
                if(isi.length()>200){
                    isi=isi.substring(0,200);
                }
                if(jalankan("insert into bridging_surat_kontrol_exp values(?,?,?,?,?,?,?,?,now(),'0000-00-00 00:00:00')",
                        sep,Valid.SetTgl(tanggalkontrol.getSelectedItem()+""),kosongStrip(kddokter.getText()),kosongStrip(nmdokter.getText()),
                        kosongStrip(kdpoli.getText()),kosongStrip(nmpoli.getText()),isi,akses.getkode())){
                    System.out.println("Notifikasi : rujukan expired SEP "+sep+" ditandai oleh "+akses.getkode());
                }else{
                    JOptionPane.showMessageDialog(null,"Gagal menandai rujukan expired...!!");
                }
            }
        }
        perbaruiTampilan();
    }

    private static String kosongStrip(String isi){
        return (isi==null||isi.trim().equals(""))?"-":isi.trim();
    }

    private static boolean jalankan(String sql,String... isi){
        PreparedStatement ps=null;
        try {
            ps=koneksiDB.condb().prepareStatement(sql);
            for(int i=0;i<isi.length;i++){
                ps.setString(i+1,isi[i]);
            }
            ps.executeUpdate();
            return true;
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
            return false;
        } finally{
            if(ps!=null){
                try { ps.close(); } catch (Exception e) {}
            }
        }
    }
}
