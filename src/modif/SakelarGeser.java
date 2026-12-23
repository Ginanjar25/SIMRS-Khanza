package modif;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import javax.swing.JComponent;
import javax.swing.Timer;

/**
 * Sakelar geser (toggle) berbentuk kapsul : hijau bila hidup, abu-abu bila mati. Klik hanya memanggil
 * {@link #saatKlik}; yang mengubah status adalah pemanggil lewat {@link #setHidup}, supaya perubahan
 * bisa dikonfirmasi lebih dulu. Geseran bola dianimasikan.
 */
public class SakelarGeser extends JComponent {
    private static final Color HIJAU=new Color(27,158,75),ABU=new Color(176,176,176);
    private boolean hidup=false;
    private float posisi=0f; //0 = kiri (mati), 1 = kanan (hidup)
    private Runnable saatKlik;
    private final Timer animasi;

    public SakelarGeser(){
        setPreferredSize(new Dimension(60,30));
        setOpaque(false);
        animasi=new Timer(15,evt->{
            float tujuan=hidup?1f:0f;
            posisi+=(tujuan-posisi)*0.35f;
            if(Math.abs(tujuan-posisi)<0.02f){
                posisi=tujuan;
                ((Timer)evt.getSource()).stop();
            }
            repaint();
        });
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if(isEnabled()&&(saatKlik!=null)){
                    saatKlik.run();
                }
            }
        });
    }

    public void saatKlik(Runnable aksi){
        this.saatKlik=aksi;
    }

    public boolean isHidup(){
        return hidup;
    }

    public void setHidup(boolean hidup){
        this.hidup=hidup;
        animasi.start();
    }

    @Override
    public void setEnabled(boolean aktif){
        super.setEnabled(aktif);
        setCursor(aktif?Cursor.getPredefinedCursor(Cursor.HAND_CURSOR):Cursor.getDefaultCursor());
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g){
        Graphics2D g2=(Graphics2D)g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        int lebar=getWidth()-2,tinggi=getHeight()-2;
        float campur=posisi;
        Color warna=new Color(
                (int)(ABU.getRed()+(HIJAU.getRed()-ABU.getRed())*campur),
                (int)(ABU.getGreen()+(HIJAU.getGreen()-ABU.getGreen())*campur),
                (int)(ABU.getBlue()+(HIJAU.getBlue()-ABU.getBlue())*campur));
        if(!isEnabled()){
            warna=new Color(warna.getRed(),warna.getGreen(),warna.getBlue(),110);
        }
        g2.setColor(warna);
        g2.fill(new RoundRectangle2D.Float(1,1,lebar,tinggi,tinggi,tinggi));
        int garis=tinggi-6;
        float x=3+(lebar-garis-4)*campur;
        //bayangan tipis di bawah bola
        g2.setColor(new Color(0,0,0,40));
        g2.fill(new Ellipse2D.Float(x,4.5f,garis,garis));
        g2.setColor(isEnabled()?Color.WHITE:new Color(255,255,255,200));
        g2.fill(new Ellipse2D.Float(x,3.5f,garis,garis));
        g2.setColor(new Color(0,0,0,35));
        g2.setStroke(new BasicStroke(1f));
        g2.draw(new Ellipse2D.Float(x,3.5f,garis,garis));
        g2.dispose();
    }
}
