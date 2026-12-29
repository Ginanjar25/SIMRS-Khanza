package modif;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.JButton;
import javax.swing.Timer;

/**
 * Tombol berbentuk chip (pil membulat dengan titik status), gaya sama dengan IndikatorIHS.Chip di Registrasi.
 * Bisa dipakai di file .form NetBeans (palette/class modif.TombolChip) agar tampil di preview.
 * Properti: warna (warna status), berdenyut (titik berkedip untuk menarik perhatian).
 */
public class TombolChip extends JButton {
    public static final Color ABU=new Color(110,120,135),MERAH=new Color(211,47,47),
            HIJAU=new Color(27,158,75),KUNING=new Color(242,183,5),BIRU=new Color(25,118,210);

    private Color warna=ABU;
    private boolean berdenyut=false,disorot=false;
    private float denyut=1f,langkah=-0.06f;
    private final Timer animasi;

    public TombolChip(){
        this("Chip");
    }

    public TombolChip(String teks){
        super(teks);
        setFont(new Font("Tahoma",Font.BOLD,11));
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setOpaque(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setPreferredSize(new Dimension(100,23));
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) { disorot=true; repaint(); }
            @Override
            public void mouseExited(MouseEvent e) { disorot=false; repaint(); }
        });
        animasi=new Timer(60,e->{
            denyut=denyut+langkah;
            if((denyut<=0.3f)||(denyut>=1f)){
                langkah=-langkah;
                denyut=Math.max(0.3f,Math.min(1f,denyut));
            }
            repaint();
        });
    }

    public Color getWarna(){
        return warna;
    }

    public void setWarna(Color warna){
        this.warna=warna==null?ABU:warna;
        repaint();
    }

    public boolean isBerdenyut(){
        return berdenyut;
    }

    public void setBerdenyut(boolean berdenyut){
        this.berdenyut=berdenyut;
        if(berdenyut&&isShowing()){
            animasi.start();
        }else{
            animasi.stop();
            denyut=1f;
        }
        repaint();
    }

    @Override
    public void addNotify(){
        super.addNotify();
        if(berdenyut){
            animasi.start();
        }
    }

    @Override
    public void removeNotify(){
        animasi.stop();
        super.removeNotify();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2=(Graphics2D)g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        boolean ditekan=getModel().isArmed()&&getModel().isPressed();
        int tinggi=Math.min(getHeight()-2,19),atas=(getHeight()-tinggi)/2,titik=7,kiri=8,jarak=6;
        int lebar=getWidth()-1;
        //latar dan garis tepi
        g2.setColor(campur(warna,ditekan?0.65f:(disorot?0.78f:0.88f)));
        g2.fillRoundRect(0,atas,lebar,tinggi,tinggi,tinggi);
        g2.setColor(campur(warna,disorot?0.35f:0.55f));
        g2.setStroke(new BasicStroke(1f));
        g2.drawRoundRect(0,atas,lebar,tinggi,tinggi,tinggi);
        //titik status dengan lingkar halus
        Color w=isEnabled()?warna:ABU;
        int ty=atas+(tinggi-titik)/2;
        g2.setColor(new Color(w.getRed(),w.getGreen(),w.getBlue(),(int)(70*denyut)));
        g2.fillOval(kiri-2,ty-2,titik+4,titik+4);
        g2.setColor(new Color(w.getRed(),w.getGreen(),w.getBlue(),(int)(255*denyut)));
        g2.fillOval(kiri,ty,titik,titik);
        //teks tebal, dipotong "..." bila tidak muat
        g2.setFont(getFont());
        FontMetrics fm=g2.getFontMetrics();
        String teks=getText()==null?"":getText();
        int muat=lebar-(kiri+titik+jarak)-8;
        if(fm.stringWidth(teks)>muat){
            while((teks.length()>0)&&(fm.stringWidth(teks+"...")>muat)){
                teks=teks.substring(0,teks.length()-1);
            }
            teks=teks+"...";
        }
        g2.setColor(isEnabled()?gelap(warna):campur(ABU,0.3f));
        g2.drawString(teks,kiri+titik+jarak,atas+(tinggi-fm.getHeight())/2+fm.getAscent());
        g2.dispose();
    }

    /** Warna dicampur putih, porsi 0 = warna asli, 1 = putih. */
    private static Color campur(Color w,float porsi){
        return new Color((int)(w.getRed()+(255-w.getRed())*porsi),
                (int)(w.getGreen()+(255-w.getGreen())*porsi),
                (int)(w.getBlue()+(255-w.getBlue())*porsi));
    }

    private static Color gelap(Color w){
        return new Color((int)(w.getRed()*0.62f),(int)(w.getGreen()*0.62f),(int)(w.getBlue()*0.62f));
    }
}
