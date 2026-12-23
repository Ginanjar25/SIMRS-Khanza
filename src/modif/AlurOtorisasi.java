package modif;

import java.awt.Component;
import javax.swing.JOptionPane;

/**
 * Alur permintaan otorisasi di PC petugas, dipakai gerbang Encounter (No.Rawat) dan gerbang IHS pasien (No.RM) :
 * Ajukan, lalu disetujui supervisor/IT dari PC mana saja lewat tombol Otorisasi di Registrasi.
 */
public final class AlurOtorisasi {
    private AlurOtorisasi(){
    }

    /**
     * @param jenis OtorisasiEncounter.ENCOUNTER atau IHS_PASIEN
     * @param noRawat kunci untuk ENCOUNTER ("-" untuk IHS_PASIEN); @param noRm kunci untuk IHS_PASIEN
     * @return true bila permintaan terkirim (atau sudah menunggu), pemanggil boleh menutup dialognya.
     * @param pesan masalah yang ditampilkan dan dicatat; @param judulMasalah kalimat pembuka dialog
     */
    public static boolean minta(Component induk,OtorisasiEncounter otorisasi,String jenis,String noRawat,String noRm,String pesan,String judulMasalah){
        OtorisasiEncounter.Permintaan terakhir=otorisasi.terakhir(jenis,noRawat,noRm);
        if((terakhir!=null)&&terakhir.status.equals("MENUNGGU")){
            JOptionPane.showMessageDialog(induk,"Permintaan otorisasi sudah diajukan ("+terakhir.dimintaOleh+", "+terakhir.waktuDiminta.substring(0,16)
                    +") dan menunggu persetujuan supervisor/IT.\n\nSetelah disetujui, ulangi langkah tadi (Simpan / Cetak Barcode RM).",
                    "Otorisasi",JOptionPane.INFORMATION_MESSAGE);
            return true;
        }
        String tambahan="";
        if((terakhir!=null)&&terakhir.status.equals("DITOLAK")){
            tambahan="\n\nPermintaan sebelumnya ditolak"+(terakhir.catatan.equals("")?"":" : "+terakhir.catatan)+".";
        }
        Object[] pilihan={"Ajukan Otorisasi","Tutup"};
        int jawab=JOptionPane.showOptionDialog(induk,judulMasalah+"\n\n"+pesan
                +"\n\nSupervisor atau IT dapat memberi otorisasi agar proses ini tetap dilanjutkan."+tambahan,
                "Otorisasi",JOptionPane.DEFAULT_OPTION,JOptionPane.WARNING_MESSAGE,null,pilihan,pilihan[1]);
        if(jawab==0){
            javax.swing.JTextArea isian=new javax.swing.JTextArea(4,40);
            isian.setLineWrap(true);
            isian.setWrapStyleWord(true);
            Object[] isi={"Alasan proses ini perlu dilanjutkan :",new javax.swing.JScrollPane(isian)};
            if(JOptionPane.showConfirmDialog(induk,isi,"Ajukan Otorisasi",JOptionPane.OK_CANCEL_OPTION,JOptionPane.PLAIN_MESSAGE)!=JOptionPane.OK_OPTION){
                return false;
            }
            if(isian.getText().trim().equals("")){
                JOptionPane.showMessageDialog(induk,"Alasan harus diisi.","Ajukan Otorisasi",JOptionPane.WARNING_MESSAGE);
                return false;
            }
            if(otorisasi.ajukan(jenis,noRawat,noRm,isian.getText(),pesan)){
                JOptionPane.showMessageDialog(induk,"Permintaan otorisasi terkirim.\nMintalah supervisor/IT menyetujuinya lewat tombol Otorisasi di Registrasi,\nlalu ulangi langkah tadi (Simpan / Cetak Barcode RM).",
                        "Ajukan Otorisasi",JOptionPane.INFORMATION_MESSAGE);
                return true;
            }
            JOptionPane.showMessageDialog(induk,"Permintaan gagal dikirim, coba lagi atau hubungi IT.","Ajukan Otorisasi",JOptionPane.WARNING_MESSAGE);
        }
        return false;
    }
}
