package modif;

import fungsi.sekuel;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import javax.swing.AbstractButton;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.JTextComponent;

/**
 * Mengisi dokter otomatis saat registrasi ke unit penunjang.
 * Laboratorium ke dokter Sp.PK, Radiologi ke dokter Sp.Rad, Apotek ke dokter penanggung jawab,
 * dan pilihan dokternya dikunci.
 */
public class DokterUnit {
    private final sekuel Sequel=new sekuel();
    private String diisiOtomatis="";

    private String kodeDokter(String kdPoli){
        if(kdPoli.equals("U0012")){
            return "D29"; //dr. Diana Arwati Sp.PK
        }else if(kdPoli.equals("U0013")){
            return "D26"; //dr. Eliana Indrakusuma Sp.Rad
        }else if(kdPoli.equals("U0029")){
            return "233"; //PJ Apotek
        }
        return "";
    }

    private String namaDokter(String kode){
        return Sequel.cariIsi("select dokter.nm_dokter from dokter where dokter.status='1' and dokter.kd_dokter=?",kode);
    }

    /**
     * Kunci kode dan tombol pilih dokter selama unit yang terisi adalah unit penunjang.
     * Mengikuti isi kode unit, sehingga terbuka lagi saat unit diganti atau form direset.
     */
    public void pasangKunci(JTextComponent kdPoli,JTextComponent kdDokter,JTextComponent nmDokter,AbstractButton pilihDokter){
        kdPoli.getDocument().addDocumentListener(new DocumentListener() {
            private void atur(){
                String kode=kodeDokter(kdPoli.getText());
                //bila dokternya tidak ada di database, pilihan tetap dibuka agar registrasi tidak macet
                boolean kunci=(!kode.equals(""))&&(!namaDokter(kode).equals(""));
                pilihDokter.setEnabled(!kunci);
                kdDokter.setEditable(!kunci);
            }
            @Override
            public void insertUpdate(DocumentEvent e) { atur(); }
            @Override
            public void removeUpdate(DocumentEvent e) { atur(); }
            @Override
            public void changedUpdate(DocumentEvent e) { atur(); }
        });
        //kode unit diketik lalu pindah dengan mouse, dokter tetap diisi
        kdPoli.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                if(!e.isTemporary()&&!kodeDokter(kdPoli.getText()).equals("")){
                    isi(kdPoli.getText(),kdDokter,nmDokter);
                }
            }
        });
    }

    public void isi(String kdPoli,JTextComponent kdDokter,JTextComponent nmDokter){
        String kode=kodeDokter(kdPoli);
        if(!kode.equals("")){
            String nama=namaDokter(kode);
            if(!nama.equals("")){
                kdDokter.setText(kode);
                nmDokter.setText(nama);
                diisiOtomatis=kode;
            }
        }else if((!diisiOtomatis.equals(""))&&kdDokter.getText().equals(diisiOtomatis)){
            //pindah ke unit lain, dokter bawaan unit penunjang jangan terbawa
            kdDokter.setText("");
            nmDokter.setText("");
            diisiOtomatis="";
        }
    }
}
