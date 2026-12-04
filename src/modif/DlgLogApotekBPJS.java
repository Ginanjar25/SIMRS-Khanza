package modif;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.text.SimpleDateFormat;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

/**
 * Jendela Log Request / Response Apotek Online BPJS (untuk screenshot UAT dan penelusuran masalah).
 * Isi diambil dari LogApotekBPJS dan diperbarui otomatis setiap ada request baru.
 */
public class DlgLogApotekBPJS extends JDialog {
    private static DlgLogApotekBPJS aktif;
    private static final ObjectMapper MAPPER=new ObjectMapper();
    private final SimpleDateFormat jam=new SimpleDateFormat("dd-MM-yyyy HH:mm:ss");
    private final DefaultTableModel tabMode;
    private final JTable tabel;
    private final JTextArea teksRequest=new JTextArea(),teksResponse=new JTextArea();
    private final JLabel labelUrl=new JLabel(" ");
    private final JCheckBox ikuti=new JCheckBox("Ikuti request terbaru",true);
    private final JCheckBox diAtas=new JCheckBox("Selalu di atas",true);
    private List<LogApotekBPJS.Catatan> isi;
    private final Runnable segarkan=this::tampil;

    /** Buka (atau munculkan) jendela log. */
    public static void tampilkan(){
        if(aktif==null||!aktif.isDisplayable()){
            aktif=new DlgLogApotekBPJS();
        }
        aktif.setVisible(true);
        aktif.toFront();
    }

    public DlgLogApotekBPJS(){
        super((java.awt.Frame)null,"Log Request / Response Apotek Online BPJS",false);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setAlwaysOnTop(true);
        setSize(1150,720);
        setLocationRelativeTo(null);

        tabMode=new DefaultTableModel(null,new Object[]{"Waktu","Metode","Endpoint","Kode","Pesan","Durasi"}){
            @Override public boolean isCellEditable(int r,int c){ return false; }
        };
        tabel=new JTable(tabMode);
        tabel.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tabel.setRowHeight(22);
        int[] lebar={135,60,330,55,430,60};
        for(int i=0;i<lebar.length;i++){
            tabel.getColumnModel().getColumn(i).setPreferredWidth(lebar[i]);
        }
        tabel.getSelectionModel().addListSelectionListener(e->{ if(!e.getValueIsAdjusting()){ tampilDetail(); } });

        Font mono=new Font("Consolas",Font.PLAIN,13);
        for(JTextArea t:new JTextArea[]{teksRequest,teksResponse}){
            t.setEditable(false);
            t.setFont(mono);
            t.setLineWrap(true);
            t.setWrapStyleWord(false);
        }
        JScrollPane gulirReq=new JScrollPane(teksRequest), gulirRes=new JScrollPane(teksResponse);
        gulirReq.setBorder(BorderFactory.createTitledBorder("REQUEST"));
        gulirRes.setBorder(BorderFactory.createTitledBorder("RESPONSE"));
        JSplitPane detail=new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,gulirReq,gulirRes);
        detail.setResizeWeight(0.45);

        JPanel bawah=new JPanel(new BorderLayout());
        labelUrl.setFont(new Font("Tahoma",Font.BOLD,12));
        labelUrl.setBorder(BorderFactory.createEmptyBorder(4,6,4,6));
        bawah.add(labelUrl,BorderLayout.NORTH);
        bawah.add(detail,BorderLayout.CENTER);

        JScrollPane gulirTabel=new JScrollPane(tabel);
        gulirTabel.setPreferredSize(new Dimension(100,220));
        JSplitPane utama=new JSplitPane(JSplitPane.VERTICAL_SPLIT,gulirTabel,bawah);
        utama.setResizeWeight(0.3);

        JPanel tombol=new JPanel(new FlowLayout(FlowLayout.LEFT));
        tombol.setBackground(new Color(215,225,215));
        JButton bersih=new JButton("Bersihkan Log"), tutup=new JButton("Tutup");
        bersih.addActionListener(e->LogApotekBPJS.bersihkan());
        tutup.addActionListener(e->dispose());
        diAtas.addActionListener(e->setAlwaysOnTop(diAtas.isSelected()));
        ikuti.setOpaque(false);
        diAtas.setOpaque(false);
        tombol.add(ikuti);
        tombol.add(diAtas);
        tombol.add(bersih);
        tombol.add(tutup);
        tombol.add(new JLabel("   Buka jendela ini dengan Ctrl+Shift+L"));

        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(utama,BorderLayout.CENTER);
        getContentPane().add(tombol,BorderLayout.SOUTH);

        LogApotekBPJS.dengar(segarkan);
        tampil();
    }

    @Override
    public void dispose(){
        LogApotekBPJS.lepas(segarkan);
        super.dispose();
    }

    private void tampil(){
        int pilih=tabel.getSelectedRow();
        isi=LogApotekBPJS.semua();
        tabMode.setRowCount(0);
        for(LogApotekBPJS.Catatan c:isi){
            JsonNode meta=metaData(c.response);
            tabMode.addRow(new Object[]{
                jam.format(c.waktu),c.metode,endpoint(c.url),meta.path("code").asText(),meta.path("message").asText(),c.durasi<0?"-":c.durasi+" ms"
            });
        }
        if(tabMode.getRowCount()>0){
            int baris=ikuti.isSelected()||pilih<0||pilih>=tabMode.getRowCount()?0:pilih;
            tabel.setRowSelectionInterval(baris,baris);
        }else{
            labelUrl.setText(" ");
            teksRequest.setText("");
            teksResponse.setText("");
        }
    }

    private void tampilDetail(){
        int r=tabel.getSelectedRow();
        if(r<0||isi==null||r>=isi.size()){
            return;
        }
        LogApotekBPJS.Catatan c=isi.get(r);
        labelUrl.setText(c.metode+"  "+c.url+"   ("+jam.format(c.waktu)+")");
        teksRequest.setText(c.request.trim().isEmpty()?"(tanpa body)":rapikan(c.request));
        teksResponse.setText(rapikanResponse(c.response));
        teksRequest.setCaretPosition(0);
        teksResponse.setCaretPosition(0);
    }

    private static String endpoint(String url){
        int i=url.indexOf("-rest");
        int j=i<0?-1:url.indexOf('/',i);
        return j<0?url:url.substring(j);
    }

    /** response berbentuk metaData JSON diikuti isi response (JSON / teks), bisa juga satu objek JSON utuh. */
    private static JsonNode metaData(String response){
        try{
            JsonNode n=MAPPER.readTree(pecah(response)[0]);
            return n.has("metaData")?n.path("metaData"):n;
        }catch(Exception e){
            return MAPPER.createObjectNode();
        }
    }

    private static String[] pecah(String s){
        s=s==null?"":s.trim();
        if(!s.startsWith("{")){
            return new String[]{s,""};
        }
        int level=0;
        boolean kutip=false;
        for(int i=0;i<s.length();i++){
            char ch=s.charAt(i);
            if(ch=='"'&&(i==0||s.charAt(i-1)!='\\')){
                kutip=!kutip;
            }else if(!kutip&&ch=='{'){
                level++;
            }else if(!kutip&&ch=='}'){
                level--;
                if(level==0){
                    return new String[]{s.substring(0,i+1),s.substring(i+1).trim()};
                }
            }
        }
        return new String[]{s,""};
    }

    private static String rapikanResponse(String response){
        String[] b=pecah(response);
        try{
            com.fasterxml.jackson.databind.node.ObjectNode gabung=MAPPER.createObjectNode();
            JsonNode awal=MAPPER.readTree(b[0]);
            if(awal.has("metaData")||awal.has("response")){
                return rapikan(b[0]);
            }
            gabung.set("metaData",awal);
            if(!b[1].isEmpty()){
                try{
                    gabung.set("response",MAPPER.readTree(b[1]));
                }catch(Exception e){
                    gabung.put("response",b[1]);
                }
            }else{
                gabung.putNull("response");
            }
            return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(gabung);
        }catch(Exception e){
            return response;
        }
    }

    private static String rapikan(String json){
        try{
            return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(MAPPER.readTree(json));
        }catch(Exception e){
            return json;
        }
    }
}
