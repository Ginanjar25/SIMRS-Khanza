package modif;

import fungsi.AntrianPoli;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JOptionPane;
import javax.swing.JTable;
import javax.swing.RowFilter;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.border.TitledBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableColumn;
import javax.swing.table.TableColumnModel;
import javax.swing.table.TableRowSorter;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Antrean Dokter Hari Ini (Akses Anjungan): perawat rawat jalan mengatur akses anjungan tiap dokter + poli hari ini.
 *
 * Daftar diambil dari anjungan (GET {URLAPIANTRIANANJUNGAN}/tutup, lihat SettingAnjungan.urlAntreanAnjungan): hanya dokter + poli yang ada di jadwal hari ini.
 * Tiap dokter punya tiga pilihan:
 * - Buka    = dibuka manual (side_db.anjungan_buka_antrean), tetap buka walau jam praktik sudah lewat.
 * - Default = mengikuti jadwal praktik (tidak ada baris di kedua tabel).
 * - Tutup   = ditutup manual (side_db.anjungan_tutup_antrean): kartu dokter hilang dari layar display FO dan
 *             dokter tidak bisa dipilih di menu Daftar Onsite anjungan. Alasan wajib dipilih: Dokter Cuti / Pendaftaran
 *             Ditutup (side_db.anjungan_tutup_alasan, kode CUTI / SELESAI).
 * Semua pilihan hanya berlaku hari ini; besok kembali ke Default.
 * Kolom Menunggu: jumlah tiket anjungan hari ini yang belum dilayani FO (MENUNGGU / DIPANGGIL) per dokter + poli.
 *
 * Form ini dibuat dengan kode (tanpa .form NetBeans).
 */
public class DlgAntreanDokterOnOff extends javax.swing.JDialog {
    private static final int KOL_AKSES = 0, KOL_POLI = 1, KOL_DOKTER = 2, KOL_JAM = 3, KOL_PASIEN = 4, KOL_KET = 5, KOL_JADWAL = 6, KOL_ALASAN = 7, KOL_MENUNGGU = 8;
    private static final String BUKA = AntrianPoli.AKSES_BUKA, DEFAULT = AntrianPoli.AKSES_DEFAULT, TUTUP = AntrianPoli.AKSES_TUTUP;
    private static final String[] PILIHAN = {BUKA, DEFAULT, TUTUP}, LABEL_PILIHAN = {"Buka", "Default", "Tutup"};
    private static final int LEBAR = 630, TINGGI = 720, LEBAR_TOMBOL = 186;
    private static final Color ORANYE = new Color(196, 110, 0);

    private static final Color HIJAU = new Color(22, 128, 90), MERAH = new Color(210, 50, 50),
        BIRU_MUDA = new Color(214, 232, 250), GARIS = new Color(200, 205, 210);

    private final AntrianPoli antriPoli = new AntrianPoli();
    private final RegistrasiAnjungan registrasi = new RegistrasiAnjungan();
    private final List<String[]> kode = new ArrayList<>(); // per baris model: {kd_poli, kd_dokter}
    private final DefaultTableModel model;
    private final widget.Table tabel = new widget.Table();
    private final TableRowSorter<DefaultTableModel> urut;
    private final widget.TextBox TCari = new widget.TextBox();
    private final widget.ComboBox CmbStatus = new widget.ComboBox();
    private final widget.Label LInfo = new widget.Label();
    private boolean memuat = false;

    public DlgAntreanDokterOnOff(java.awt.Frame parent, boolean modal) {
        super(parent, modal);
        setTitle("Antrean Dokter Hari Ini (Akses Anjungan)");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        model = new DefaultTableModel(null, new String[]{"Akses Anjungan", "Poliklinik", "Dokter", "Jam Praktik", "Pasien", "Keterangan", "Jadwal Buka", "Alasan Tutup", "Menunggu"}) {
            @Override public Class<?> getColumnClass(int c) {
                return c == KOL_PASIEN || c == KOL_MENUNGGU ? Integer.class : c == KOL_JADWAL ? Boolean.class : String.class;
            }
            // tidak ada editor: pilihan diubah lewat klik tombol (lihat klikPilihan)
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        tabel.setModel(model);
        urut = new TableRowSorter<>(model);
        tabel.setRowSorter(urut);
        // yang tampil hanya Dokter, Pasien, Menunggu, Akses Anjungan; kolom lain tetap di model (pencarian & KartuDokter)
        TableColumnModel kolom = tabel.getColumnModel();
        TableColumn kAkses = kolom.getColumn(KOL_AKSES), kDokter = kolom.getColumn(KOL_DOKTER), kPasien = kolom.getColumn(KOL_PASIEN),
            kMenunggu = kolom.getColumn(KOL_MENUNGGU);
        kolom.removeColumn(kolom.getColumn(KOL_ALASAN));
        kolom.removeColumn(kolom.getColumn(KOL_JADWAL));
        kolom.removeColumn(kolom.getColumn(KOL_KET));
        kolom.removeColumn(kolom.getColumn(KOL_JAM));
        kolom.removeColumn(kolom.getColumn(KOL_POLI));
        kolom.moveColumn(kolom.getColumnIndex("Akses Anjungan"), kolom.getColumnCount() - 1);
        tabel.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        tabel.setRowHeight(58);
        kAkses.setMinWidth(LEBAR_TOMBOL + 14);
        kAkses.setMaxWidth(LEBAR_TOMBOL + 14);
        kPasien.setMinWidth(55);
        kPasien.setMaxWidth(55);
        kMenunggu.setMinWidth(70);
        kMenunggu.setMaxWidth(70);
        kDokter.setHeaderValue("Dokter / Poliklinik");
        tabel.setDefaultRenderer(Object.class, new WarnaStatus());
        tabel.setDefaultRenderer(Integer.class, new WarnaStatus());
        kAkses.setCellRenderer(new TombolPilihan());
        kDokter.setCellRenderer(new KartuDokter());
        tabel.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                klikPilihan(e);
            }
        });
        tabel.addMouseMotionListener(new java.awt.event.MouseMotionAdapter() {
            @Override public void mouseMoved(java.awt.event.MouseEvent e) {
                tabel.setCursor(Cursor.getPredefinedCursor(pilihanDiTitik(e.getPoint()) != null ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
            }
        });
        tabel.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override public void keyPressed(java.awt.event.KeyEvent e) {
                // B / D / T pada baris terpilih = klik Buka / Default / Tutup
                String mode = e.getKeyCode() == java.awt.event.KeyEvent.VK_B ? BUKA
                    : e.getKeyCode() == java.awt.event.KeyEvent.VK_D ? DEFAULT
                    : e.getKeyCode() == java.awt.event.KeyEvent.VK_T ? TUTUP : null;
                if (mode != null && tabel.getSelectedRow() >= 0 && !memuat) {
                    ubahAkses(tabel.convertRowIndexToModel(tabel.getSelectedRow()), mode);
                    e.consume();
                }
            }
        });

        widget.InternalFrame bingkai = new widget.InternalFrame();
        bingkai.setBorder(BorderFactory.createTitledBorder(BorderFactory.createLineBorder(new Color(240, 245, 235)),
            "::[ Antrean Dokter Hari Ini (Akses Anjungan) ]::", TitledBorder.DEFAULT_JUSTIFICATION, TitledBorder.DEFAULT_POSITION,
            new Font("Tahoma", 0, 11), new Color(50, 50, 50)));
        bingkai.setLayout(new BorderLayout(1, 1));

        widget.Label petunjuk = new widget.Label();
        // lebar teks dibatasi agar membungkus ke bawah (px pada HTML Swing dibesarkan 4/3, jadi dikali 3/4)
        petunjuk.setText("<html><body style='width:" + ((LEBAR - 50) * 3 / 4) + "px'>Pilih akses anjungan tiap dokter hari ini: "
            + "<b>Buka</b> = dibuka manual (tetap buka walau jam praktik lewat), <b>Default</b> = mengikuti jadwal, "
            + "<b>Tutup</b> = antrean <b>DITUTUP</b> dengan alasan <b>Dokter Cuti</b> / <b>Pendaftaran Ditutup</b> (kartu dokter hilang "
            + "dari display FO dan tidak bisa dipilih di Daftar Onsite; klik Tutup lagi untuk mengganti alasan). "
            + "Dokter <b>Default</b> yang jam praktiknya sudah lewat <b>ditutup otomatis</b>; pilih <b>Buka</b> bila masih menerima pasien. "
            + "Kolom <b>Menunggu</b> = tiket anjungan yang belum dilayani FO. "
            + "Bisa juga tekan <b>B</b> / <b>D</b> / <b>T</b> pada baris terpilih.</body></html>");
        petunjuk.setBorder(BorderFactory.createEmptyBorder(6, 8, 2, 8));

        widget.panelisi atas = new widget.panelisi();
        atas.setLayout(new BorderLayout());
        atas.add(petunjuk, BorderLayout.NORTH);
        javax.swing.JPanel barisCari = new javax.swing.JPanel(new FlowLayout(FlowLayout.LEFT, 5, 5));
        barisCari.setOpaque(false);
        widget.Label lCari = new widget.Label();
        lCari.setText("Cari :");
        lCari.setPreferredSize(new Dimension(40, 23));
        barisCari.add(lCari);
        TCari.setPreferredSize(new Dimension(LEBAR - 295, 23));
        TCari.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { saring(); }
            @Override public void removeUpdate(DocumentEvent e) { saring(); }
            @Override public void changedUpdate(DocumentEvent e) { saring(); }
        });
        barisCari.add(TCari);
        CmbStatus.setModel(new javax.swing.DefaultComboBoxModel<>(new String[]{"Semua Status", "Buka", "Tutup", "Tutup - Cuti", "Tutup - Pendaftaran Ditutup", "Override Manual"}));
        CmbStatus.setPreferredSize(new Dimension(190, 23));
        CmbStatus.addActionListener(e -> saring());
        barisCari.add(CmbStatus);
        atas.add(barisCari, BorderLayout.SOUTH);
        bingkai.add(atas, BorderLayout.NORTH);

        widget.ScrollPane gulir = new widget.ScrollPane();
        gulir.setViewportView(tabel);
        bingkai.add(gulir, BorderLayout.CENTER);

        widget.panelisi bawah = new widget.panelisi();
        bawah.setLayout(new BorderLayout());
        LInfo.setBorder(BorderFactory.createEmptyBorder(4, 8, 0, 8));
        bawah.add(LInfo, BorderLayout.NORTH);
        javax.swing.JPanel barisTombol = new javax.swing.JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 6));
        barisTombol.setOpaque(false);
        bawah.add(barisTombol, BorderLayout.CENTER);

        widget.Button BtnReset = new widget.Button();
        BtnReset.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/Cancel-2-16x16.png")));
        BtnReset.setMnemonic('R');
        BtnReset.setText("Reset Semua ke Default");
        BtnReset.setPreferredSize(new Dimension(180, 30));
        BtnReset.addActionListener(e -> resetSemua());
        barisTombol.add(BtnReset);

        widget.Button BtnMuat = new widget.Button();
        BtnMuat.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/refresh.png")));
        BtnMuat.setMnemonic('M');
        BtnMuat.setText("Muat Ulang");
        BtnMuat.setPreferredSize(new Dimension(120, 30));
        BtnMuat.addActionListener(e -> muat());
        barisTombol.add(BtnMuat);

        widget.Button BtnKeluar = new widget.Button();
        BtnKeluar.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/exit.png")));
        BtnKeluar.setMnemonic('K');
        BtnKeluar.setText("Keluar");
        BtnKeluar.setPreferredSize(new Dimension(100, 30));
        BtnKeluar.addActionListener(e -> dispose());
        barisTombol.add(BtnKeluar);
        bingkai.add(bawah, BorderLayout.SOUTH);

        getContentPane().add(bingkai, BorderLayout.CENTER);
        // tinggi menyesuaikan layar bila monitor pendek (misal 1366x768)
        int tinggiLayar = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds().height;
        setSize(LEBAR, Math.min(TINGGI, tinggiLayar - 20));
        setMinimumSize(new Dimension(460, 400));
        // selama form terbuka, tiap 1 menit cek dokter Default yang jam praktiknya sudah lewat lalu tutup otomatis
        cekOtomatis.setRepeats(true);
        cekOtomatis.start();
    }

    private final javax.swing.Timer cekOtomatis = new javax.swing.Timer(60000, e -> muat(true));

    @Override
    public void dispose() {
        cekOtomatis.stop();
        super.dispose();
    }

    /** muat: ambil daftar dokter + poli hari ini dari anjungan (di belakang layar agar form tidak macet). */
    public void muat() {
        muat(false);
    }

    /**
     * muat; sebelum tabel diisi, dokter mode Default yang jam praktiknya sudah lewat ditutup otomatis.
     * diam = true (dari timer): tanpa kursor tunggu / pesan error, dan tabel hanya dimuat ulang bila ada yang ditutup
     * agar pilihan baris petugas tidak hilang tiap menit.
     */
    private void muat(final boolean diam) {
        if (memuat) {
            return;
        }
        memuat = true;
        if (!diam) {
            LInfo.setText("Memuat dari anjungan...");
            setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        }
        new SwingWorker<Object[], Void>() {
            @Override protected Object[] doInBackground() throws Exception {
                JSONArray daftar = antriPoli.daftarAntreanHariIni();
                Map<String, String[]> bukaManual = antriPoli.bukaManualHariIni();
                Map<String, String> alasanTutup = antriPoli.alasanTutupHariIni();
                int ditutup = tutupJamLewat(daftar, bukaManual, alasanTutup);
                Map<String, Integer> menunggu;
                try {
                    menunggu = registrasi.jumlahMenungguPerDokter();
                } catch (Exception e) {
                    System.out.println("Notifikasi : " + e);
                    menunggu = new java.util.HashMap<>();
                }
                return new Object[]{daftar, bukaManual, alasanTutup, ditutup, menunggu};
            }
            @SuppressWarnings("unchecked")
            @Override protected void done() {
                setCursor(Cursor.getDefaultCursor());
                try {
                    Object[] hasil = get();
                    if (!diam || (Integer) hasil[3] > 0) {
                        isiTabel((JSONArray) hasil[0], (Map<String, String[]>) hasil[1], (Map<String, String>) hasil[2], (Map<String, Integer>) hasil[4]);
                    } else {
                        // cek tiap menit tanpa perubahan akses: cukup perbarui jumlah menunggu agar pilihan baris tidak hilang
                        perbaruiMenunggu((Map<String, Integer>) hasil[4]);
                    }
                } catch (Exception e) {
                    if (diam) {
                        return; // cek tiap menit: gagal diam saja agar konsol tidak penuh, dicoba lagi menit berikutnya
                    }
                    Throwable sebab = e.getCause() != null ? e.getCause() : e;
                    LInfo.setText("Gagal memuat.");
                    JOptionPane.showMessageDialog(DlgAntreanDokterOnOff.this,
                        "Daftar antrean dokter tidak bisa diambil dari anjungan:\n" + sebab.getMessage()
                        + "\n\nAlamat: " + SettingAnjungan.urlAntreanAnjungan() + "/tutup"
                        + "\n(dari entry " + SettingAnjungan.sumberUrlAntrean("URLAPIANTRIANANJUNGAN", true) + " di setting/database.xml)"
                        + "\n\nPastikan aplikasi anjungan berjalan dan alamat tersebut benar.",
                        "Antrean Dokter", JOptionPane.ERROR_MESSAGE);
                } finally {
                    memuat = false;
                }
            }
        }.execute();
    }

    /**
     * Tutup otomatis dokter mode Default (belum ditutup, tidak dibuka manual) yang jam selesai praktiknya sudah lewat
     * menurut jam server database. Data daftar & alasanTutup ikut diperbarui agar tabel langsung benar.
     * Jadwal lewat tengah malam (jam selesai <= jam mulai) dilewati. Dipanggil di thread latar.
     */
    private int tutupJamLewat(JSONArray daftar, Map<String, String[]> bukaManual, Map<String, String> alasanTutup) {
        String sekarang = antriPoli.jamServer();
        if (sekarang.length() < 5) {
            return 0;
        }
        int jumlah = 0;
        for (int i = 0; i < daftar.length(); i++) {
            JSONObject d = daftar.optJSONObject(i);
            if (d == null || d.optBoolean("ditutup")) continue;
            String kunci = d.optString("kd_poli") + "|" + d.optString("kd_dokter");
            String mulai = jam5(d.optString("jam_mulai")), selesai = jam5(d.optString("jam_selesai"));
            if (bukaManual.containsKey(kunci) || selesai.isEmpty() || selesai.compareTo(mulai) <= 0 || sekarang.compareTo(selesai) < 0) {
                continue;
            }
            try {
                if (antriPoli.tutupOtomatis(d.optString("kd_poli"), d.optString("kd_dokter"))) {
                    d.put("ditutup", true);
                    d.put("ditutup_oleh", AntrianPoli.ALASAN_OTOMATIS);
                    d.put("jam_tutup", sekarang);
                    alasanTutup.put(kunci, AntrianPoli.ALASAN_OTOMATIS);
                    jumlah++;
                }
            } catch (Exception e) {
                // gagal diam saja (berjalan tiap menit), dicoba lagi pada pemeriksaan berikutnya
            }
        }
        return jumlah;
    }

    /** "08:00:00" / "8:00" → "08:00"; kosong bila bukan jam. */
    private static String jam5(String jam) {
        jam = jam == null ? "" : jam.trim();
        if (jam.matches("\\d:\\d{2}.*")) {
            jam = "0" + jam;
        }
        return jam.matches("\\d{2}:\\d{2}.*") ? jam.substring(0, 5) : "";
    }

    /** Jumlah tiket anjungan yang belum dilayani (MENUNGGU / DIPANGGIL) untuk dokter + poli tsb, 0 bila tidak ada. */
    private static int menunggu(Map<String, Integer> menunggu, String kdPoli, String kdDokter) {
        Integer n = menunggu.get(kdPoli + "|" + kdDokter);
        return n == null ? 0 : n;
    }

    private void perbaruiMenunggu(Map<String, Integer> menunggu) {
        for (int i = 0; i < kode.size() && i < model.getRowCount(); i++) {
            int n = menunggu(menunggu, kode.get(i)[0], kode.get(i)[1]);
            if (!Integer.valueOf(n).equals(model.getValueAt(i, KOL_MENUNGGU))) {
                model.setValueAt(n, i, KOL_MENUNGGU);
            }
        }
    }

    private void isiTabel(JSONArray daftar, Map<String, String[]> bukaManual, Map<String, String> alasanTutup, Map<String, Integer> menunggu) {
        model.setRowCount(0);
        kode.clear();
        int buka = 0, tutup = 0, manual = 0, cuti = 0, selesai = 0, otomatis = 0, totalMenunggu = 0;
        for (int i = 0; i < daftar.length(); i++) {
            JSONObject d = daftar.optJSONObject(i);
            if (d == null) continue;
            String kdPoli = d.optString("kd_poli"), kdDokter = d.optString("kd_dokter");
            boolean jadwalBuka = d.optBoolean("jadwal_buka");
            String[] manualBuka = bukaManual.get(kdPoli + "|" + kdDokter);
            String mode, ket, alasan = alasanTutup.containsKey(kdPoli + "|" + kdDokter) ? alasanTutup.get(kdPoli + "|" + kdDokter) : "";
            if (d.optBoolean("ditutup") && AntrianPoli.ALASAN_OTOMATIS.equals(alasan)) {
                // ditutup sistem karena jam praktik lewat: pilihan tetap Default (bukan override petugas)
                mode = DEFAULT;
                ket = "Tutup otomatis (jam praktik lewat) • " + d.optString("jam_tutup");
                tutup++;
                otomatis++;
            } else if (d.optBoolean("ditutup")) {
                mode = TUTUP;
                String oleh = d.optString("ditutup_oleh");
                ket = (alasan.isEmpty() ? "Ditutup manual" : namaAlasan(alasan) + " • ditutup")
                    + " • " + d.optString("jam_tutup") + (oleh.isEmpty() ? "" : " oleh " + oleh);
                tutup++;
                manual++;
                if (AntrianPoli.ALASAN_CUTI.equals(alasan)) {
                    cuti++;
                } else if (AntrianPoli.ALASAN_SELESAI.equals(alasan)) {
                    selesai++;
                }
            } else if (manualBuka != null) {
                alasan = "";
                mode = BUKA;
                ket = "Dibuka manual • " + manualBuka[0] + (manualBuka[1] == null || manualBuka[1].isEmpty() ? "" : " oleh " + manualBuka[1]);
                buka++;
                manual++;
            } else {
                alasan = "";
                mode = DEFAULT;
                String selesaiJam = jam5(d.optString("jam_selesai"));
                ket = "Anjungan buka (sesuai jadwal" + (selesaiJam.isEmpty() ? "" : ", tutup otomatis " + selesaiJam) + ")";
                buka++;
            }
            int jumlahMenunggu = menunggu(menunggu, kdPoli, kdDokter);
            totalMenunggu += jumlahMenunggu;
            model.addRow(new Object[]{mode, d.optString("nm_poli"), d.optString("nm_dokter"),
                d.optString("jam_mulai") + " - " + d.optString("jam_selesai"), d.optInt("pasien"), ket, jadwalBuka, alasan, jumlahMenunggu});
            kode.add(new String[]{kdPoli, kdDokter});
        }
        LInfo.setText("<html>Total: <b>" + daftar.length() + "</b> dokter &nbsp;&bull;&nbsp; Menunggu: <b>" + totalMenunggu
            + "</b> pasien &nbsp;&bull;&nbsp; Buka: <b>" + buka
            + "</b> &nbsp;&bull;&nbsp; Tutup: <b>" + tutup + "</b>" + (tutup == 0 ? "" : " (Otomatis " + otomatis + ", Cuti " + cuti + ", Pendaftaran Ditutup " + selesai + ")")
            + " &nbsp;&bull;&nbsp; Override manual: <b>" + manual + "</b></html>");
        saring();
    }

    private static String namaAlasan(String alasan) {
        return AntrianPoli.ALASAN_CUTI.equals(alasan) ? "Dokter Cuti" : AntrianPoli.ALASAN_SELESAI.equals(alasan) ? "Pendaftaran Ditutup" : alasan;
    }

    /** Pilihan (BUKA/DEFAULT/TUTUP) di bawah titik mouse, null bila bukan di tombol pilihan. */
    private String pilihanDiTitik(java.awt.Point p) {
        int baris = tabel.rowAtPoint(p), kolom = tabel.columnAtPoint(p);
        if (baris < 0 || kolom != tabel.convertColumnIndexToView(KOL_AKSES)) {
            return null;
        }
        Rectangle sel = tabel.getCellRect(baris, kolom, false);
        int x0 = sel.x + (sel.width - LEBAR_TOMBOL) / 2;
        int i = (p.x - x0) * PILIHAN.length / LEBAR_TOMBOL;
        return p.x < x0 || i >= PILIHAN.length ? null : PILIHAN[i];
    }

    private void klikPilihan(java.awt.event.MouseEvent e) {
        if (memuat || !SwingUtilities.isLeftMouseButton(e)) {
            return;
        }
        String mode = pilihanDiTitik(e.getPoint());
        if (mode != null) {
            ubahAkses(tabel.convertRowIndexToModel(tabel.rowAtPoint(e.getPoint())), mode);
        }
    }

    private void ubahAkses(int baris, String mode) {
        String modeLama = String.valueOf(model.getValueAt(baris, KOL_AKSES));
        // Tutup pada dokter yang sudah ditutup = ganti alasan (Cuti / Pendaftaran Ditutup)
        if (mode.equals(modeLama) && !TUTUP.equals(mode)) {
            return;
        }
        String[] k = kode.get(baris);
        String siapa = model.getValueAt(baris, KOL_DOKTER) + " (" + model.getValueAt(baris, KOL_POLI) + ")";
        String alasan = "";
        if (TUTUP.equals(mode)) {
            // menutup antrean berdampak ke anjungan: wajib pilih alasan; pilihan lain langsung
            String alasanLama = String.valueOf(model.getValueAt(baris, KOL_ALASAN));
            Object[] tombol = {"Dokter Cuti", "Pendaftaran Ditutup", "Batal"};
            int jawab = JOptionPane.showOptionDialog(this,
                (TUTUP.equals(modeLama) ? "Antrean " + siapa + " sudah ditutup"
                    + (alasanLama.isEmpty() ? "" : " (" + namaAlasan(alasanLama) + ")") + ".\nGanti alasan tutup?\n\n"
                    : "Tutup antrean " + siapa + " hari ini?\n\n"
                    + "- Kartu dokter ini hilang dari layar display FO.\n"
                    + "- Dokter ini tidak bisa dipilih lagi di menu Daftar Onsite anjungan.\n\n")
                + "Pilih alasan:",
                "Tutup Antrean Dokter", JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, tombol,
                AntrianPoli.ALASAN_SELESAI.equals(alasanLama) ? tombol[1] : tombol[0]);
            if (jawab == 0) {
                alasan = AntrianPoli.ALASAN_CUTI;
            } else if (jawab == 1) {
                alasan = AntrianPoli.ALASAN_SELESAI;
            } else {
                return;
            }
            if (alasan.equals(alasanLama)) {
                return;
            }
        }
        model.setValueAt(mode, baris, KOL_AKSES); // pilihan langsung berpindah, status pasti dari anjungan saat muat ulang
        model.setValueAt(alasan, baris, KOL_ALASAN);
        tabel.repaint();
        try {
            antriPoli.setAksesAntrean(k[0], k[1], mode, alasan);
        } catch (Exception e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(this, "Gagal mengubah akses antrean " + siapa + ":\n" + e.getMessage());
        }
        SwingUtilities.invokeLater(this::muat);
    }

    /** Kembalikan semua dokter yang di-override (Buka/Tutup manual) ke Default. */
    private void resetSemua() {
        if (memuat) {
            return;
        }
        List<Integer> override = new ArrayList<>();
        for (int i = 0; i < model.getRowCount(); i++) {
            if (!DEFAULT.equals(model.getValueAt(i, KOL_AKSES))) {
                override.add(i);
            }
        }
        if (override.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Semua dokter sudah Default (mengikuti jadwal).");
            return;
        }
        int jawab = JOptionPane.showConfirmDialog(this,
            "Kembalikan " + override.size() + " dokter yang dibuka/ditutup manual ke Default (mengikuti jadwal)?",
            "Reset Semua ke Default", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (jawab != JOptionPane.YES_OPTION) {
            return;
        }
        StringBuilder gagal = new StringBuilder();
        for (int i : override) {
            String[] k = kode.get(i);
            try {
                antriPoli.setAksesAntrean(k[0], k[1], DEFAULT);
            } catch (Exception e) {
                e.printStackTrace();
                gagal.append("\n- ").append(model.getValueAt(i, KOL_DOKTER)).append(": ").append(e.getMessage());
            }
        }
        if (gagal.length() > 0) {
            JOptionPane.showMessageDialog(this, "Sebagian gagal dikembalikan ke Default:" + gagal);
        }
        muat();
    }

    private void saring() {
        List<RowFilter<DefaultTableModel, Integer>> syarat = new ArrayList<>();
        String t = TCari.getText().trim();
        if (!t.isEmpty()) {
            syarat.add(RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(t), KOL_POLI, KOL_DOKTER));
        }
        final int status = CmbStatus.getSelectedIndex();
        if (status > 0) {
            syarat.add(new RowFilter<DefaultTableModel, Integer>() {
                @Override public boolean include(Entry<? extends DefaultTableModel, ? extends Integer> e) {
                    String mode = String.valueOf(e.getValue(KOL_AKSES)), alasan = String.valueOf(e.getValue(KOL_ALASAN));
                    switch (status) {
                        case 1: return !TUTUP.equals(mode) && !AntrianPoli.ALASAN_OTOMATIS.equals(alasan);
                        case 2: return TUTUP.equals(mode) || AntrianPoli.ALASAN_OTOMATIS.equals(alasan);
                        case 3: return TUTUP.equals(mode) && AntrianPoli.ALASAN_CUTI.equals(alasan);
                        case 4: return TUTUP.equals(mode) && AntrianPoli.ALASAN_SELESAI.equals(alasan);
                        default: return !DEFAULT.equals(mode);
                    }
                }
            });
        }
        urut.setRowFilter(syarat.isEmpty() ? null : RowFilter.andFilter(syarat));
    }

    private Color latarBaris(int barisTampil, boolean pilih) {
        if (pilih) {
            return tabel.getSelectionBackground();
        }
        int b = tabel.convertRowIndexToModel(barisTampil);
        String mode = String.valueOf(model.getValueAt(b, KOL_AKSES));
        return TUTUP.equals(mode) ? new Color(255, 240, 240)
            : AntrianPoli.ALASAN_OTOMATIS.equals(model.getValueAt(b, KOL_ALASAN)) ? new Color(242, 242, 242) : barisTampil % 2 == 0 ? Color.WHITE : new Color(247, 249, 251);
    }

    /** Kolom Akses Anjungan: tiga tombol bersambung Buka | Default | Tutup, yang aktif diberi warna. */
    private class TombolPilihan extends javax.swing.JComponent implements javax.swing.table.TableCellRenderer {
        private String mode = DEFAULT;
        private Color latar = Color.WHITE;

        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean pilih, boolean fokus, int r, int c) {
            mode = String.valueOf(v);
            latar = latarBaris(r, pilih);
            setToolTipText("Klik Buka / Default / Tutup (atau tekan B / D / T)");
            return this;
        }

        @Override
        protected void paintComponent(java.awt.Graphics g) {
            java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
            g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setColor(latar);
            g2.fillRect(0, 0, getWidth(), getHeight());
            int h = 26, x0 = (getWidth() - LEBAR_TOMBOL) / 2, y = (getHeight() - h) / 2, w = LEBAR_TOMBOL / PILIHAN.length;
            java.awt.Shape bentuk = new java.awt.geom.RoundRectangle2D.Float(x0, y, w * PILIHAN.length, h, 8, 8);
            g2.setColor(Color.WHITE);
            g2.fill(bentuk);
            g2.setFont(new Font("Tahoma", Font.PLAIN, 11));
            java.awt.FontMetrics fm = g2.getFontMetrics();
            java.awt.Shape klipAwal = g2.getClip();
            g2.clip(bentuk);
            for (int i = 0; i < PILIHAN.length; i++) {
                boolean aktif = PILIHAN[i].equals(mode);
                Color isi = !aktif ? null : BUKA.equals(mode) ? HIJAU : TUTUP.equals(mode) ? MERAH : BIRU_MUDA;
                if (isi != null) {
                    g2.setColor(isi);
                    g2.fillRect(x0 + i * w, y, w, h);
                }
                g2.setColor(aktif && !DEFAULT.equals(mode) ? Color.WHITE : new Color(40, 40, 40));
                g2.setFont(g2.getFont().deriveFont(aktif ? Font.BOLD : Font.PLAIN));
                fm = g2.getFontMetrics();
                g2.drawString(LABEL_PILIHAN[i], x0 + i * w + (w - fm.stringWidth(LABEL_PILIHAN[i])) / 2, y + (h - fm.getHeight()) / 2 + fm.getAscent());
            }
            g2.setClip(klipAwal);
            g2.setColor(GARIS);
            for (int i = 1; i < PILIHAN.length; i++) {
                g2.drawLine(x0 + i * w, y, x0 + i * w, y + h);
            }
            g2.draw(new java.awt.geom.RoundRectangle2D.Float(x0, y, w * PILIHAN.length, h, 8, 8));
            g2.dispose();
        }
    }

    /** Warna latar baris: antrean ditutup merah muda, lainnya selang-seling. */
    private class WarnaStatus extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean pilih, boolean fokus, int r, int c) {
            Component k = super.getTableCellRendererComponent(t, v, pilih, fokus, r, c);
            k.setBackground(latarBaris(r, pilih));
            int kolomModel = t.convertColumnIndexToModel(c);
            boolean adaMenunggu = kolomModel == KOL_MENUNGGU && v instanceof Integer && (Integer) v > 0;
            if (!pilih) {
                k.setForeground(adaMenunggu ? ORANYE : new Color(50, 50, 50));
            }
            k.setFont(k.getFont().deriveFont(adaMenunggu ? Font.BOLD : Font.PLAIN));
            setHorizontalAlignment(kolomModel == KOL_PASIEN || kolomModel == KOL_MENUNGGU ? CENTER : LEFT);
            if (kolomModel == KOL_MENUNGGU) {
                setToolTipText("Tiket anjungan yang belum dilayani FO (MENUNGGU / DIPANGGIL)");
            }
            return k;
        }
    }

    /**
     * Kolom Dokter: nama dokter tebal, poliklinik + jam praktik, lalu keterangan status berwarna.
     * Baris yang di-override diberi garis kiri: merah (Tutup) / hijau (Buka manual).
     */
    private class KartuDokter extends WarnaStatus {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean pilih, boolean fokus, int r, int c) {
            int b = t.convertRowIndexToModel(r);
            String mode = String.valueOf(model.getValueAt(b, KOL_AKSES));
            String dokter = String.valueOf(model.getValueAt(b, KOL_DOKTER)), poli = String.valueOf(model.getValueAt(b, KOL_POLI)),
                jam = String.valueOf(model.getValueAt(b, KOL_JAM)), ket = String.valueOf(model.getValueAt(b, KOL_KET));
            boolean otomatis = AntrianPoli.ALASAN_OTOMATIS.equals(model.getValueAt(b, KOL_ALASAN));
            String warna = TUTUP.equals(mode) ? "#c62828" : otomatis ? "#6e6e6e" : "#16805a";
            String teks = "<html><b>" + html(dokter) + "</b><br>" + html(poli) + " &middot; " + html(jam)
                + "<br><font color='" + warna + "'>&#9679; " + html(ket) + "</font></html>";
            Component k = super.getTableCellRendererComponent(t, teks, pilih, fokus, r, c);
            Color garis = TUTUP.equals(mode) ? MERAH : BUKA.equals(mode) ? HIJAU : null;
            setBorder(garis == null ? BorderFactory.createEmptyBorder(0, 8, 0, 4)
                : BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 4, 0, 0, garis), BorderFactory.createEmptyBorder(0, 4, 0, 4)));
            setToolTipText(dokter + " | " + poli + " | " + jam + " | " + ket);
            return k;
        }

        private String html(String s) {
            return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        }
    }
}
