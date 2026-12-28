package modif;

import java.awt.Color;
import java.awt.Container;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/**
 * Baris status SATUSEHAT bayi di Ranap Gabung (simrskhanza.DlgRanapGabung), tampilan sama dengan lampu di Registrasi/IGD
 * (IndikatorIHS.Chip), untuk bayi yang dipilih di tabel :
 *  - chip IHS      : Siap / Mendaftarkan... / belum terbit (klik : Perbaikan IHS tab Bayi)
 *  - chip Encounter: OK / Mengirim... / otorisasi / tertahan / belum terkirim (klik : kirim ulang lewat SatuSehatBayiGabung)
 * Ikut sakelar Encounter TPP. Dipanggil dari thread tampilan.
 */
public class IndikatorBayiGabung {
    private static final Color HIJAU=new Color(27,158,75),KUNING=new Color(242,183,5),
                               MERAH=new Color(217,48,37),ABU=new Color(140,140,140);
    private final EncounterTPP encounter=new EncounterTPP();
    private final widget.Label judul=new widget.Label();
    private final IndikatorIHS.Chip chipIhs=new IndikatorIHS.Chip(),chipEncounter=new IndikatorIHS.Chip();
    private String noRawat="",noRm="";
    //aksi saat chip diklik, sesuai status yang sedang tampil
    private boolean ihsBisaDiperbaiki=false,encounterBisaDikirim=false;
    private Runnable segarkan;

    /**
     * @param x,y letak baris (label "SATUSEHAT :" selebar 100, mengikuti label form Ranap Gabung)
     * @param segarkan dipanggil setelah perbaikan/kirim ulang (mis. tampil() form), boleh null
     */
    public void pasang(Container form,int x,int y,Runnable segarkan){
        this.segarkan=segarkan;
        judul.setText("SATUSEHAT :");
        judul.setVisible(false);
        form.add(judul);
        form.add(chipIhs);
        form.add(chipEncounter);
        setLetak(x,y);
        chipIhs.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if(ihsBisaDiperbaiki&&!noRm.equals("")){
                    DlgQuickFixIHSTPP.buka(chipIhs,noRm);
                }
                segarkan();
            }
        });
        chipEncounter.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if(encounterBisaDikirim&&!noRawat.equals("")){
                    SatuSehatBayiGabung.kirimManual(chipEncounter,noRawat,IndikatorBayiGabung.this.segarkan);
                }
                segarkan();
            }
        });
    }

    /** Letak baris mengikuti baris data ayah yang bergeser saat bayi kembar ditambah. */
    public void setLetak(int x,int y){
        judul.setBounds(x,y,100,23);
        chipIhs.setBounds(x+110,y,230,23);
        chipEncounter.setBounds(x+346,y,340,23);
    }

    /** no_rawat bayi yang sedang ditampilkan, kosong bila tidak ada. */
    public String getNoRawat(){
        return noRawat;
    }

    /** Tinggi baris status, 0 bila sakelar Encounter TPP mati. */
    public int tinggiBaris(){
        return EncounterTPP.aktif()?30:0;
    }

    private void segarkan(){
        if(segarkan!=null){
            segarkan.run();
        }else{
            tampilkan(noRawat);
        }
    }

    /** @param nomor no_rawat bayi yang dipilih di tabel, kosong = sembunyikan */
    public void tampilkan(String nomor){
        noRawat=(nomor==null)?"":nomor.trim();
        noRm="";
        ihsBisaDiperbaiki=false;
        encounterBisaDikirim=false;
        EncounterTPP.Data data=null;
        if(EncounterTPP.aktif()&&!noRawat.equals("")){
            try{
                data=encounter.baca(noRawat);
            }catch(Exception e){
                System.out.println("Notifikasi : "+e);
            }
        }
        if((data==null)||!data.gabung){
            judul.setVisible(false);
            chipIhs.setVisible(false);
            chipEncounter.setVisible(false);
            return;
        }
        EncounterSatuSehat.Kunjungan k=data.kunjungan;
        noRm=k.noRm;
        boolean sedang=SatuSehatBayiGabung.sedangDiproses(noRawat);
        judul.setVisible(true);
        boolean ihsSiap=!k.ihsPasien.equals("");
        if(ihsSiap){
            chipIhs.tampil(HIJAU,"IHS Siap",k.ihsPasien,"IHS "+k.ihsPasien+" (bayi, terdaftar dengan NIK ibu)",false,false);
        }else if(sedang){
            chipIhs.tampil(ABU,"Mendaftarkan IHS...","","Bayi sedang didaftarkan ke SATUSEHAT dengan NIK ibu.",false,true);
        }else{
            ihsBisaDiperbaiki=true;
            chipIhs.tampil(MERAH,"IHS belum terbit","klik untuk perbaiki",
                    "Bayi belum terdaftar di SATUSEHAT. Klik untuk membuka Perbaikan IHS (tab Bayi, didaftarkan dengan NIK ibu).",true,false);
        }
        if(!data.idEncounter.equals("")){
            chipEncounter.tampil(HIJAU,"Encounter OK",data.idEncounter,"ID Encounter rawat inap bayi "+data.idEncounter,false,false);
            return;
        }
        if(sedang){
            chipEncounter.tampil(ABU,"Mengirim Encounter...","","Encounter rawat inap bayi sedang dikirim ke SATUSEHAT.",false,true);
            return;
        }
        OtorisasiEncounter.Permintaan minta=encounter.permintaanOtorisasi(noRawat);
        if((minta!=null)&&minta.status.equals("AKTIF")){
            encounterBisaDikirim=true;
            chipEncounter.tampil(KUNING,"Dilanjutkan (otorisasi)","klik untuk kirim ulang",
                    "Supervisor/IT mengizinkan bayi ini dilanjutkan tanpa Encounter. Klik untuk mencoba kirim ulang.",true,false);
            return;
        }else if((minta!=null)&&minta.status.equals("MENUNGGU")){
            chipEncounter.tampil(KUNING,"Menunggu otorisasi","diajukan "+minta.waktuDiminta.substring(11,16),
                    "Permintaan otorisasi menunggu supervisor/IT (tombol Otorisasi di Registrasi). "+minta.pesanGagal,false,false);
            return;
        }
        String kurang=EncounterSatuSehat.syaratKurang(k);
        if(!kurang.equals("")){
            String ringkas=kurang.startsWith("Dokter")?"DPJP ranap belum diisi":
                    kurang.startsWith("NIK dokter")?"NIK DPJP belum valid":"lokasi belum dipetakan";
            chipEncounter.tampil(MERAH,"Encounter tertahan",ringkas,kurang,false,false);
            return;
        }
        encounterBisaDikirim=true;
        String ditolak=((minta!=null)&&minta.status.equals("DITOLAK"))?" Otorisasi sebelumnya ditolak.":"";
        chipEncounter.tampil(ihsSiap?KUNING:MERAH,"Belum terkirim","klik untuk kirim",
                (ihsSiap?"IHS bayi siap, Encounter rawat inap belum terkirim.":"IHS bayi belum terbit, Encounter belum bisa dikirim.")
                +ditolak+" Klik untuk mengirim IHS & Encounter bayi.",true,false);
    }
}
