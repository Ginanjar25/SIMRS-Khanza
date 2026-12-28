package modif;

import fungsi.akses;
import fungsi.sekuel;
import java.awt.Container;
import java.awt.Rectangle;
import javax.swing.DefaultComboBoxModel;

/**
 * Pilihan iterasi resep di form Validasi Obat / Validasi Obat Kronis.
 * Kotak teks Iter (isi dari dokter, tidak bisa diedit) diganti combo di posisi yang sama,
 * sehingga petugas farmasi bisa merevisi iterasi bila dokter salah input.
 * Nilai disimpan ke side_db.resep_obat_info.iter ("0","1","2") setelah validasi berhasil,
 * sebelum resep iterasi dibuat otomatis (ResepIterasiOtomatis.setelahValidasi).
 */
public class PilihIterasiValidasi {
    private static final String[] PILIHAN={"Tidak","1x","2x"};
    private final sekuel Sequel=new sekuel();
    private final widget.ComboBox cmbIter=new widget.ComboBox();
    private String iterdokter="0";
    private boolean adainfo=false;

    /**
     * Memasang combo menggantikan kotak teks Iter pada panel yang sama.
     * Selalu aktif, tidak tergantung saklar AKTIFKANITERASIOTOMATIS.
     */
    public PilihIterasiValidasi(widget.TextBox tIter){
        cmbIter.setModel(new DefaultComboBoxModel(PILIHAN));
        cmbIter.setName("cmbIterValidasi");
        cmbIter.setToolTipText("Iterasi resep (isi dari dokter, bisa direvisi petugas farmasi)");
        Container panel=tIter.getParent();
        if(panel!=null){
            Rectangle b=tIter.getBounds();
            cmbIter.setBounds(b.x,b.y,b.width,b.height);
            tIter.setVisible(false);
            panel.add(cmbIter);
        }
    }

    /** Mengisi pilihan dari side_db.resep_obat_info. Resep iterasi (Iterasi Ke 1/2) tidak bisa diubah. */
    public void tampil(String noresep){
        iterdokter=Sequel.cariIsi("select resep_obat_info.iter from side_db.resep_obat_info where resep_obat_info.no_resep=?",noresep);
        adainfo=!iterdokter.equals("");
        if(!iterdokter.equals("1")&&!iterdokter.equals("2")){
            iterdokter="0";
        }
        cmbIter.setSelectedIndex(Integer.parseInt(iterdokter));
        cmbIter.setEnabled(!ResepIterasiBPJS.isIterasi(noresep));
    }

    /** Nilai iterasi terpilih: "0", "1" atau "2". */
    public String getIter(){
        return String.valueOf(cmbIter.getSelectedIndex());
    }

    /** Menyimpan revisi iterasi bila berbeda dari isian dokter. Dipanggil setelah validasi berhasil. */
    public void simpan(String noresep){
        if(!cmbIter.isEnabled()||getIter().equals(iterdokter)){
            return;
        }
        boolean berhasil;
        if(adainfo){
            berhasil=Sequel.mengedittf("side_db.resep_obat_info","no_resep=?","iter=?",2,new String[]{getIter(),noresep});
        }else{
            berhasil=Sequel.menyimpantf2("side_db.resep_obat_info","?,?,?","Data Info Resep Obat",3,new String[]{noresep,getIter(),"Tidak"});
        }
        if(berhasil){
            System.out.println("Notifikasi : iterasi resep "+noresep+" direvisi dari "+iterdokter+" menjadi "+getIter()+" oleh "+akses.getkode());
            iterdokter=getIter();
            adainfo=true;
        }
    }
}
