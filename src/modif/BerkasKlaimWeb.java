/*
 * Berkas Klaim BPJS rawat jalan / rawat inap dari aplikasi web casemix (khanzarspw), dibuka di dalam Khanza
 * seperti SSRME (WebView JavaFX). Sengaja tanpa tombol buka di browser: berkas hanya boleh dilihat di dalam Khanza.
 *
 * Link ditandatangani dengan kunci khusus Khanza, bukan APP_KEY web:
 *   {URLBERKASKLAIMWEB}/khanza/berkas-klaim/{rajal|igd|ranap}/{no_rawat}?kd_jbtn=&nip=&waktu=&sig=
 *   sig = hex HMAC-SHA256("jenis|no_rawat|kd_jbtn|nip|waktu", KUNCIBERKASKLAIMWEB), waktu = detik Unix.
 * Web mengecek tanda tangan & masa berlaku (KHANZA_LINK_DETIK, bawaan 5 menit), lalu mengarahkan ke
 * link berkas klaim bertanda tangan Laravel yang berlaku 8 jam.
 *
 * kd_jbtn diambil sama dengan login web: petugas.kd_jbtn sesuai NIP user, atau "DOK" untuk dokter.
 * Tombol Bridging Eklaim di halaman hanya muncul untuk jabatan casemix (diatur web).
 *
 * Setting di setting/database.xml : URLBERKASKLAIMWEB dan
 * KUNCIBERKASKLAIMWEB (dienkripsi EnkripsiAES).
 */

package modif;

import fungsi.akses;
import fungsi.koneksiDB;
import fungsi.sekuel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.net.URLEncoder;
import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.embed.swing.JFXPanel;
import javafx.scene.Scene;
import javafx.scene.web.WebEngine;
import javafx.scene.web.WebView;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.swing.BorderFactory;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

public final class BerkasKlaimWeb extends javax.swing.JDialog {
    private final sekuel Sequel=new sekuel();
    private final widget.InternalFrame internalFrame1=new widget.InternalFrame();
    private final widget.panelisi panelInfo=new widget.panelisi();
    private final widget.panelisi panelTombol=new widget.panelisi();
    private final widget.PanelBiasa panelContent=new widget.PanelBiasa();
    private final widget.Label lblPasien=new widget.Label();
    private final widget.Label lblStatus=new widget.Label();
    private final widget.Button btnMuatUlang=new widget.Button();
    private final widget.Button btnKeluar=new widget.Button();
    private JFXPanel jfxPanel;
    private WebEngine engine;
    private String noRawat="";
    private String jenis="rajal";

    public BerkasKlaimWeb(java.awt.Frame parent,boolean modal) {
        super(parent,modal);
        setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);
        setUndecorated(true);
        setResizable(false);

        internalFrame1.setBorder(BorderFactory.createTitledBorder(BorderFactory.createLineBorder(new Color(240,245,235)),
                "::[ Summary ]::",javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION,
                javax.swing.border.TitledBorder.DEFAULT_POSITION,new java.awt.Font("Tahoma",0,11),new Color(50,50,50)));
        internalFrame1.setLayout(new BorderLayout(1,1));

        panelInfo.setLayout(new java.awt.GridLayout(1,1));
        panelInfo.setPreferredSize(new Dimension(44,26));
        panelInfo.add(lblPasien);
        lblStatus.setForeground(new Color(0,100,80));
        internalFrame1.add(panelInfo,BorderLayout.PAGE_START);

        panelContent.setBorder(null);
        panelContent.setLayout(new BorderLayout());
        internalFrame1.add(panelContent,BorderLayout.CENTER);

        panelTombol.setPreferredSize(new Dimension(44,54));
        panelTombol.setLayout(new FlowLayout(FlowLayout.LEFT,5,9));

        btnMuatUlang.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/Search-16x16.png")));
        btnMuatUlang.setText("Muat Ulang");
        btnMuatUlang.setMnemonic('M');
        btnMuatUlang.setToolTipText("Alt+M");
        btnMuatUlang.setPreferredSize(new Dimension(120,30));
        btnMuatUlang.addActionListener(e->muat());
        panelTombol.add(btnMuatUlang);

        btnKeluar.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/exit.png")));
        btnKeluar.setText("Keluar");
        btnKeluar.setMnemonic('K');
        btnKeluar.setToolTipText("Alt+K");
        btnKeluar.setPreferredSize(new Dimension(100,30));
        btnKeluar.addActionListener(e->dispose());
        panelTombol.add(btnKeluar);
        // hanya terisi saat memuat / gagal memuat, di sebelah tombol
        lblStatus.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        lblStatus.setPreferredSize(new Dimension(600,30));
        panelTombol.add(lblStatus);
        internalFrame1.add(panelTombol,BorderLayout.PAGE_END);

        getContentPane().add(internalFrame1,BorderLayout.CENTER);
        setSize(1000,680);
    }

    /** @param norawat no_rawat rawat jalan yang berkas klaimnya dibuka */
    public void setNoRawat(String norawat){
        jenis="rajal";
        tampilkan(norawat);
    }

    /** @param norawat no_rawat rawat inap yang berkas klaimnya dibuka */
    public void setNoRawatRanap(String norawat){
        jenis="ranap";
        tampilkan(norawat);
    }

    /** @param norawat no_rawat pasien IGD: hanya awal medis IGD, triase, resume, lab, radiologi, dan billing */
    public void setNoRawatIgd(String norawat){
        jenis="igd";
        tampilkan(norawat);
    }

    private void tampilkan(String norawat){
        noRawat=norawat==null?"":norawat.trim();
        lblPasien.setText("  No.Rawat : "+noRawat+"   |   Pasien : "+Sequel.cariIsi(
                "select concat(reg_periksa.no_rkm_medis,' - ',pasien.nm_pasien) from reg_periksa inner join pasien "+
                "on reg_periksa.no_rkm_medis=pasien.no_rkm_medis where reg_periksa.no_rawat=?",noRawat));
        muat();
    }

    private void status(String teks){
        SwingUtilities.invokeLater(()->lblStatus.setText("  "+teks));
    }

    /** membuat link baru (link Khanza hanya berlaku beberapa menit) lalu memuatnya di WebView */
    private void muat(){
        String url=buatLink();
        if(url.equals("")){
            return;
        }
        status("Memuat berkas klaim...");
        loadURL(url);
    }

    /** link bertanda tangan ke web casemix, kosong bila setting belum lengkap */
    private String buatLink(){
        String alamat=koneksiDB.URLBERKASKLAIMWEB(),kunci=koneksiDB.KUNCIBERKASKLAIMWEB(),kurang="";
        if(alamat.equals("")) kurang=kurang+"- URLBERKASKLAIMWEB (alamat web casemix) di setting/database.xml\n";
        if(kunci.equals("")) kurang=kurang+"- KUNCIBERKASKLAIMWEB (terenkripsi) di setting/database.xml\n";
        if(noRawat.equals("")) kurang=kurang+"- No.Rawat masih kosong\n";
        if(!kurang.equals("")){
            JOptionPane.showMessageDialog(this,"Data untuk membuka berkas klaim belum lengkap :\n"+kurang);
            status("Setting belum lengkap");
            return "";
        }
        try{
            String nip=akses.getkode();
            String kdJbtn=Sequel.cariIsi("select petugas.kd_jbtn from petugas where petugas.nip=?",nip);
            if(kdJbtn.equals("")&&Sequel.cariInteger("select count(dokter.kd_dokter) from dokter where dokter.kd_dokter=?",nip)>0){
                kdJbtn="DOK"; // sama dengan login web casemix
            }
            String waktu=String.valueOf(System.currentTimeMillis()/1000);
            String tanda=hmac(kunci,jenis+"|"+noRawat+"|"+kdJbtn+"|"+nip+"|"+waktu);
            return alamat+"/khanza/berkas-klaim/"+jenis+"/"+noRawat+"?kd_jbtn="+URLEncoder.encode(kdJbtn,"UTF-8")+
                    "&nip="+URLEncoder.encode(nip,"UTF-8")+"&waktu="+waktu+"&sig="+tanda;
        }catch(Exception e){
            System.out.println("Notifikasi Berkas Klaim Web : "+e);
            JOptionPane.showMessageDialog(this,"Gagal membuat link berkas klaim : "+e.getMessage());
            return "";
        }
    }

    private static String hmac(String kunci,String data) throws Exception {
        Mac mac=Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(kunci.getBytes("UTF-8"),"HmacSHA256"));
        StringBuilder hasil=new StringBuilder();
        for(byte b:mac.doFinal(data.getBytes("UTF-8"))){
            hasil.append(String.format("%02x",b));
        }
        return hasil.toString();
    }

    /** WebView dibuat saat pertama kali dibutuhkan, pola sama dengan PanelSSRME */
    private void loadURL(String url){
        SwingUtilities.invokeLater(()->{
            if(jfxPanel==null){
                Platform.setImplicitExit(false);
                // JFXPanel ditempel ke form setelah scene terpasang (lihat catatan "sceneState" di PanelSSRME)
                jfxPanel=new JFXPanel();
                Platform.runLater(()->{
                    PanelSSRME.pasangPenanganErrorFx();
                    WebView view=new WebView();
                    engine=view.getEngine();
                    engine.setJavaScriptEnabled(true);
                    final java.io.File folderTmp=new java.io.File(System.getProperty("java.io.tmpdir"));
                    engine.setUserDataDirectory(new java.io.File(folderTmp,"khanza-berkasklaim-webview"));
                    engine.setOnError(ev->{
                        System.out.println("Notifikasi WebView Berkas Klaim : "+ev.getMessage());
                        if(ev.getEventType()==javafx.scene.web.WebErrorEvent.USER_DATA_DIRECTORY_ALREADY_IN_USE){
                            engine.setUserDataDirectory(new java.io.File(folderTmp,"khanza-berkasklaim-webview-"+java.util.UUID.randomUUID()));
                        }
                    });
                    // popup (target=_blank) dibuka di view yang sama
                    engine.setCreatePopupHandler(p->engine);
                    engine.setOnAlert(e->SwingUtilities.invokeLater(()->JOptionPane.showMessageDialog(this,e.getData())));
                    engine.getLoadWorker().stateProperty().addListener((o,lama,baru)->{
                        if(baru==Worker.State.SUCCEEDED){
                            if(engine.getLocation().startsWith("about:")){
                                return;
                            }
                            status("");
                        }else if(baru==Worker.State.FAILED){
                            status("Halaman gagal dimuat, periksa URLBERKASKLAIMWEB / jaringan, lalu klik \"Muat Ulang\".");
                        }
                    });
                    jfxPanel.setScene(new Scene(view));
                    SwingUtilities.invokeLater(()->{
                        panelContent.add(jfxPanel,BorderLayout.CENTER);
                        panelContent.revalidate();
                        panelContent.repaint();
                    });
                });
            }
            Platform.runLater(()->{
                if(engine!=null){
                    engine.load(url);
                }
            });
        });
    }

    /** halaman dikosongkan agar link bertanda tangan tidak tertinggal di WebView */
    @Override
    public void dispose(){
        if(jfxPanel!=null){
            Platform.runLater(()->{
                if(engine!=null){
                    engine.load("about:blank");
                }
            });
        }
        super.dispose();
    }
}
