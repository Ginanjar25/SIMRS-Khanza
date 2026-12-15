package modif;

import fungsi.koneksiDB;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Toolkit;
import java.io.File;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.JOptionPane;
import net.sf.jasperreports.engine.JRPrintElement;
import net.sf.jasperreports.engine.JRPrintPage;
import net.sf.jasperreports.engine.JRResultSetDataSource;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.base.JRBasePrintPage;
import net.sf.jasperreports.engine.util.JRLoader;
import net.sf.jasperreports.view.JasperViewer;

/**
 * Cetak beberapa report (dari query yang sama) bertumpuk dalam satu lembar A4.
 * Dipakai untuk Berkas PRB: SEP dan Surat Rujuk Balik (masing-masing setengah A4) jadi 1 halaman.
 * Halaman report ditaruh berurutan dari atas; bila lembar sudah tidak muat, lanjut ke lembar berikutnya.
 */
public class CetakReportSatuLembar {
    /** Tinggi kertas A4 dalam point. */
    public static final int TINGGI_A4=842;

    /**
     * Isi semua report lalu tampilkan di JasperViewer dengan halaman digabung per lembar A4.
     * @param daftarReport nama file .jasper, urut dari atas
     * @param folder folder report (misal "report")
     * @param judul judul jendela viewer
     * @param parameter parameter report (dipakai bersama semua report)
     * @param sql query data report
     */
    public static void tampilkan(List<String> daftarReport,String folder,String judul,Map<String,Object> parameter,String sql){
        Connection koneksi=koneksiDB.condb();
        PreparedStatement ps=null;
        ResultSet rs=null;
        List<JasperPrint> daftarHasil=new ArrayList<>();
        try {
            for(String namaReport:daftarReport){
                File file=new File(System.getProperty("user.dir")+File.separator+folder+File.separator+namaReport);
                if(!file.exists()){
                    System.out.println("Notifikasi : File report tidak ditemukan "+file.getPath());
                    continue;
                }
                try {
                    ps=koneksi.prepareStatement(sql);
                    rs=ps.executeQuery();
                    ulangStream(parameter);
                    JasperReport report=(JasperReport) JRLoader.loadObject(file);
                    daftarHasil.add(JasperFillManager.fillReport(report,parameter,new JRResultSetDataSource(rs)));
                } finally{
                    if(rs!=null){
                        rs.close();
                    }
                    if(ps!=null){
                        ps.close();
                    }
                }
            }

            if(daftarHasil.isEmpty()){
                JOptionPane.showMessageDialog(null,"Tidak ada laporan yang berhasil diproses.");
                return;
            }

            JasperViewer viewer=new JasperViewer(gabungPerLembar(daftarHasil,TINGGI_A4),false);
            viewer.setTitle(judul);
            Dimension layar=Toolkit.getDefaultToolkit().getScreenSize();
            viewer.setSize(layar.width-50,layar.height-50);
            viewer.setModalExclusionType(Dialog.ModalExclusionType.TOOLKIT_EXCLUDE);
            viewer.setLocationRelativeTo(null);
            viewer.setVisible(true);
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
            JOptionPane.showMessageDialog(null,"Report Can't view because : "+e);
        }
    }

    /**
     * Susun semua halaman hasil report bertumpuk ke lembar setinggi tinggiLembar.
     * Halaman pertama report pertama dipakai sebagai dasar (style, font, ukuran lebar).
     */
    public static JasperPrint gabungPerLembar(List<JasperPrint> daftarHasil,int tinggiLembar){
        JasperPrint gabungan=daftarHasil.get(0);
        List<JRPrintPage> daftarLembar=new ArrayList<>();
        JRPrintPage lembar=null;
        int terpakai=0,lebar=0;
        for(JasperPrint hasil:daftarHasil){
            if(hasil.getPageWidth()>lebar){
                lebar=hasil.getPageWidth();
            }
            if(hasil!=gabungan){
                // style dan origin report lain ikut didaftarkan agar viewer/ekspor tetap mengenali elemennya
                for(net.sf.jasperreports.engine.JRStyle style:hasil.getStyles()){
                    if(!gabungan.getStylesMap().containsKey(style.getName())){
                        try {
                            gabungan.addStyle(style);
                        } catch (Exception e) {
                            System.out.println("Notifikasi : "+e);
                        }
                    }
                }
                for(net.sf.jasperreports.engine.JROrigin asal:hasil.getOrigins()){
                    gabungan.addOrigin(asal);
                }
            }
            for(JRPrintPage halaman:hasil.getPages()){
                if(lembar==null||(terpakai>0&&terpakai+hasil.getPageHeight()>tinggiLembar)){
                    lembar=new JRBasePrintPage();
                    daftarLembar.add(lembar);
                    terpakai=0;
                }
                for(JRPrintElement elemen:halaman.getElements()){
                    elemen.setY(elemen.getY()+terpakai);
                    lembar.addElement(elemen);
                }
                terpakai=terpakai+hasil.getPageHeight();
            }
        }
        gabungan.getPages().clear();
        for(JRPrintPage hasilLembar:daftarLembar){
            gabungan.addPage(hasilLembar);
        }
        gabungan.setPageWidth(lebar);
        gabungan.setPageHeight(Math.max(tinggiLembar,gabungan.getPageHeight()));
        return gabungan;
    }

    /** Parameter gambar (InputStream) diulang ke awal agar bisa dibaca lagi oleh report berikutnya. */
    private static void ulangStream(Map<String,Object> parameter){
        for(Object nilai:parameter.values()){
            if(nilai instanceof InputStream && ((InputStream) nilai).markSupported()){
                try {
                    ((InputStream) nilai).reset();
                } catch (Exception e) {
                    System.out.println("Notifikasi : "+e);
                }
            }
        }
    }
}
