package modif;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import javax.swing.BorderFactory;
import javax.swing.JPanel;

/**
 * Menyisipkan PanelIcdSoap ke form penilaian awal medis yang FormInput-nya memakai layout null,
 * tanpa mengubah file .form. Panel ditaruh di posisi komponen acuan (judul bagian sesudah Diagnosis/Asesmen),
 * dan semua komponen dari posisi itu ke bawah digeser setinggi panel, ikut naik/turun saat panel dibuka/ditutup.
 */
public final class SisipanPanelIcd {
    private static final int KIRI=50,LEBAR=810,JARAK=8;

    private SisipanPanelIcd(){}

    /**
     * @param forminput    panel isian dengan layout null
     * @param acuan        komponen paling atas yang harus berada di bawah panel ICD
     * @param status       status rawat diagnosa/prosedur, "Ralan" atau "Ranap"
     * @param hakaksesform hak akses form, sebagai tambahan hak akses Diagnosa Pasien
     * @return panel ICD; panggil setNoRawat(...) saat pasien berganti
     */
    public static PanelIcdSoap pasang(JPanel forminput,Component acuan,String status,BooleanSupplier hakaksesform){
        final int posisi=acuan.getY();
        final PanelIcdSoap panel=new PanelIcdSoap(status,hakaksesform);
        final Map<Component,Integer> komponenbawah=new LinkedHashMap<>();
        for(Component komponen:forminput.getComponents()){
            if(komponen.getY()>=posisi){
                komponenbawah.put(komponen,komponen.getY());
            }
        }
        final int tinggiawal=forminput.getPreferredSize().height;
        final int lebarform=forminput.getPreferredSize().width;
        panel.setBorder(BorderFactory.createLineBorder(new Color(200,200,200)));
        forminput.add(panel);

        Runnable aturposisi=()->{
            int geser=panel.getTinggi()+JARAK;
            panel.setBounds(KIRI,posisi,LEBAR,panel.getTinggi());
            for(Map.Entry<Component,Integer> baris:komponenbawah.entrySet()){
                baris.getKey().setLocation(baris.getKey().getX(),baris.getValue()+geser);
            }
            forminput.setPreferredSize(new Dimension(lebarform,tinggiawal+geser));
            forminput.revalidate();
            forminput.repaint();
        };
        panel.setSaatBukaTutup(aturposisi);
        aturposisi.run();
        return panel;
    }
}
