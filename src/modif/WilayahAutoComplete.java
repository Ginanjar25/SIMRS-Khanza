package modif;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import javax.swing.DefaultListModel;
import javax.swing.JList;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.DefaultListCellRenderer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Autocomplete alamat pasien (kelurahan, kecamatan, kabupaten, propinsi) dari cache/*.iyem.
 * Cukup mengetik sebagian nama, daftar saran muncul di bawah kolom; panah atas/bawah memilih, Enter/klik mengisi.
 * Satu {@link Grup} = satu set 4 kolom alamat. Memilih kelurahan otomatis mengisi kecamatan, kabupaten dan propinsinya;
 * memilih wilayah induk membatasi saran kolom di bawahnya dan mengosongkan kolom yang tidak cocok lagi.
 * Selama daftar tertutup, tombol di kolom berjalan seperti semula (Enter pindah kolom, Page Up kembali); panah atas/bawah
 * kini membuka daftar saran, bukan jendela referensi.
 */
public class WilayahAutoComplete {
    /** Dipanggil setelah wilayah dipilih dari daftar saran. */
    public interface Pilihan {
        /** @param tingkat 0 propinsi, 1 kabupaten, 2 kecamatan, 3 kelurahan (kolom yang dipilih) */
        void dipilih(Grup grup,int tingkat);
    }

    /** Satu set kolom alamat berurutan propinsi, kabupaten, kecamatan, kelurahan (indeks = tingkat). */
    public static class Grup {
        private final JTextField[] kolom;
        private final String[] petunjuk;
        private final String[] kode=new String[4];
        private final Pilihan pilihan;
        private boolean internal=false;

        /**
         * @param kolom kolom teks tingkat 0..3 (propinsi, kabupaten, kecamatan, kelurahan)
         * @param petunjuk teks pengisi kolom kosong (mis. "KELURAHAN"), tingkat 0..3
         */
        public Grup(JTextField[] kolom,String[] petunjuk,Pilihan pilihan){
            this.kolom=kolom;
            this.petunjuk=petunjuk;
            this.pilihan=pilihan;
        }

        /** @return kode BPS terpilih pada tingkat tsb, null bila diisi manual / belum dipilih. */
        public String getKode(int tingkat){
            return kode[tingkat];
        }

        /** Melupakan kode terpilih (dipakai saat form dikosongkan atau data pasien dimuat dari database). */
        public void reset(){
            for(int i=0;i<4;i++){
                kode[i]=null;
            }
        }

        private String teks(int tingkat){
            String t=kolom[tingkat].getText().trim();
            return t.equals(petunjuk[tingkat])?"":t;
        }

        /** Kode induk untuk saran pada tingkat tsb : dari pilihan sebelumnya, atau ditelusuri lewat nama yang sudah terisi. */
        private String kodeInduk(int tingkat){
            if(tingkat==0){
                return null;
            }
            if(kode[tingkat-1]!=null){
                return kode[tingkat-1];
            }
            String[] nama=new String[4];
            for(int i=0;i<tingkat;i++){
                nama[i]=teks(i);
                if(nama[i].equals("")){
                    return null;
                }
            }
            return WilayahIyem.kodeSampai(tingkat-1,nama);
        }

        private void isi(int tingkat,String nama,String id){
            internal=true;
            kolom[tingkat].setText(nama.toUpperCase());
            internal=false;
            kode[tingkat]=id;
        }

        private void kosongkan(int tingkat){
            internal=true;
            kolom[tingkat].setText(petunjuk[tingkat]);
            internal=false;
            kode[tingkat]=null;
        }

        /** Mengisi pilihan, mengisi induknya, dan mengosongkan kolom di bawahnya bila induk berubah. */
        void pilih(int tingkat,WilayahIyem.Wilayah w){
            String lama=kode[tingkat];
            isi(tingkat,w.nama,w.id);
            String induk=w.induk;
            for(int i=tingkat-1;i>=0;i--){
                WilayahIyem.Wilayah p=WilayahIyem.dariId(i,induk);
                if(p==null){
                    break;
                }
                isi(i,p.nama,p.id);
                induk=p.induk;
            }
            if(lama==null||!lama.equals(w.id)){
                for(int i=tingkat+1;i<4;i++){
                    kosongkan(i);
                }
            }
            if(pilihan!=null){
                pilihan.dipilih(this,tingkat);
            }
        }

        /** Pindah ke kolom kosong berikutnya (urutan isian kelurahan ke propinsi), atau keluar grup bila sudah terisi semua. */
        void lanjut(int tingkat,KeyListener[] asli){
            for(int i=tingkat-1;i>=0;i--){
                if(teks(i).equals("")){
                    if(kolom[i].getText().equals(petunjuk[i])){
                        internal=true;
                        kolom[i].setText("");
                        internal=false;
                    }
                    kolom[i].requestFocus();
                    return;
                }
            }
            //semua kolom di bawah sudah terisi : lakukan Enter di kolom terakhir urutan isian (propinsi) agar form lanjut seperti biasa
            KeyEvent enter=new KeyEvent(kolom[0],KeyEvent.KEY_PRESSED,System.currentTimeMillis(),0,KeyEvent.VK_ENTER,'\n');
            kolom[0].requestFocus();
            if(asli!=null){
                for(KeyListener k:asli){
                    k.keyPressed(enter);
                }
            }
        }
    }

    private static final int MAKS=100;
    private static final java.awt.Font HURUF=new java.awt.Font("Tahoma",0,11);
    private final Grup grup;
    private final int tingkat;
    private final JTextField kolom;
    private final KeyListener[] asli;
    private final JPopupMenu popup=new JPopupMenu();
    private final DefaultListModel<WilayahIyem.Wilayah> model=new DefaultListModel<>();
    private final JList<WilayahIyem.Wilayah> daftar=new JList<>(model);

    /** Memasang autocomplete pada kolom; tombol bawaan kolom tetap dipanggil bila daftar sedang tertutup. */
    public static void pasang(Grup grup,int tingkat){
        WilayahIyem.muatLatar();
        new WilayahAutoComplete(grup,tingkat);
    }

    private WilayahAutoComplete(Grup grup,int tingkat){
        this.grup=grup;
        this.tingkat=tingkat;
        this.kolom=grup.kolom[tingkat];
        //pasang di depan pendengar tombol bawaan : daftar saran harus mendapat Enter/panah lebih dulu
        this.asli=kolom.getKeyListeners();
        for(KeyListener k:asli){
            kolom.removeKeyListener(k);
        }
        popup.setFocusable(false);
        popup.setBorder(javax.swing.BorderFactory.createLineBorder(new Color(150,150,150)));
        daftar.setFocusable(false);
        daftar.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        //tampilan meniru saran ICD di PanelIcdSoap : Tahoma 11, baris terpilih kuning muda, "NAMA  -  induk"
        daftar.setFont(HURUF);
        daftar.setCellRenderer(new DefaultListCellRenderer(){
            @Override
            public Component getListCellRendererComponent(JList<?> list,Object value,int index,boolean selected,boolean fokus){
                super.getListCellRendererComponent(list,tampilan((WilayahIyem.Wilayah)value),index,selected,false);
                setFont(HURUF);
                setBorder(javax.swing.BorderFactory.createEmptyBorder(2,4,2,4));
                setBackground(selected?new Color(255,244,200):Color.WHITE);
                setForeground(new Color(50,50,50));
                return this;
            }
        });
        JScrollPane gulung=new JScrollPane(daftar);
        gulung.setPreferredSize(new Dimension(480,200));
        popup.add(gulung);
        daftar.addMouseListener(new MouseAdapter(){
            @Override
            public void mouseClicked(MouseEvent e){
                int i=daftar.locationToIndex(e.getPoint());
                if(i>=0){
                    daftar.setSelectedIndex(i);
                    pilihTerpilih();
                }
            }
        });
        daftar.addMouseMotionListener(new MouseAdapter(){
            @Override
            public void mouseMoved(MouseEvent e){
                int i=daftar.locationToIndex(e.getPoint());
                if(i>=0){
                    daftar.setSelectedIndex(i);
                }
            }
        });
        kolom.addKeyListener(new KeyListener(){
            @Override
            public void keyTyped(KeyEvent e){
                for(KeyListener k:asli){
                    k.keyTyped(e);
                }
            }
            @Override
            public void keyPressed(KeyEvent e){
                if(tanganiTombol(e)){
                    e.consume();
                    return;
                }
                for(KeyListener k:asli){
                    k.keyPressed(e);
                }
            }
            @Override
            public void keyReleased(KeyEvent e){
                for(KeyListener k:asli){
                    k.keyReleased(e);
                }
            }
        });
        kolom.getDocument().addDocumentListener(new DocumentListener(){
            @Override
            public void insertUpdate(DocumentEvent e){
                berubah();
            }
            @Override
            public void removeUpdate(DocumentEvent e){
                berubah();
            }
            @Override
            public void changedUpdate(DocumentEvent e){}
        });
        kolom.addFocusListener(new FocusAdapter(){
            @Override
            public void focusLost(FocusEvent e){
                popup.setVisible(false);
            }
        });
    }

    private boolean tanganiTombol(KeyEvent e){
        int kode=e.getKeyCode();
        boolean terbuka=popup.isVisible();
        if(kode==KeyEvent.VK_UP||kode==KeyEvent.VK_DOWN){
            if(!terbuka){
                tampilkan(false);
                return true;
            }
            int n=model.getSize(),i=daftar.getSelectedIndex()+(kode==KeyEvent.VK_DOWN?1:-1);
            if(n>0){
                i=(i+n)%n;
                daftar.setSelectedIndex(i);
                daftar.ensureIndexIsVisible(i);
            }
            return true;
        }else if(terbuka&&(kode==KeyEvent.VK_ENTER||kode==KeyEvent.VK_TAB)&&daftar.getSelectedIndex()>=0){
            pilihTerpilih();
            return true;
        }else if(terbuka&&kode==KeyEvent.VK_ESCAPE){
            popup.setVisible(false);
            return true;
        }
        return false;
    }

    private void berubah(){
        if(grup.internal){
            return;
        }
        grup.kode[tingkat]=null;//diketik manual atau diisi dari data lain : kode lama tidak berlaku lagi
        if(!kolom.isFocusOwner()){
            return;
        }
        SwingUtilities.invokeLater(new Runnable(){
            @Override
            public void run(){
                tampilkan(true);
            }
        });
    }

    private void tampilkan(boolean dariKetik){
        String kata=kolom.getText().trim();
        if(kata.equals(grup.petunjuk[tingkat])){
            kata="";
        }
        if(dariKetik&&kata.equals("")){
            popup.setVisible(false);
            return;
        }
        if(!WilayahIyem.siap()){
            return;
        }
        List<WilayahIyem.Wilayah> hasil=WilayahIyem.cari(tingkat,grup.kodeInduk(tingkat),kata,MAKS);
        model.clear();
        for(WilayahIyem.Wilayah w:hasil){
            model.addElement(w);
        }
        if(hasil.isEmpty()){
            popup.setVisible(false);
            return;
        }
        daftar.setSelectedIndex(0);
        daftar.ensureIndexIsVisible(0);
        if(!popup.isVisible()){
            popup.show(kolom,0,kolom.getHeight());
        }
    }

    private void pilihTerpilih(){
        WilayahIyem.Wilayah w=daftar.getSelectedValue();
        popup.setVisible(false);
        if(w==null){
            return;
        }
        grup.pilih(tingkat,w);
        kolom.setCaretPosition(0);
        grup.lanjut(tingkat,asli);
    }

    /** Baris saran : nama; bila induk belum dipilih, ikut ditampilkan induknya agar nama kembar bisa dibedakan. */
    private String tampilan(WilayahIyem.Wilayah w){
        if(w==null){
            return "";
        }
        String konteks="";
        if(tingkat>0&&grup.kodeInduk(tingkat)==null){
            String induk=w.induk;
            for(int i=tingkat-1;i>=0;i--){
                WilayahIyem.Wilayah p=WilayahIyem.dariId(i,induk);
                if(p==null){
                    break;
                }
                konteks+=(konteks.equals("")?"":", ")+p.nama;
                induk=p.induk;
            }
        }
        return w.nama+(konteks.equals("")?"":"  -  "+konteks);
    }
}
