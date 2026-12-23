package modif;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Mencari kode wilayah BPS dari nama wilayah pasien memakai referensi cache/propinsi.iyem s.d. kelurahan.iyem
 * (referensi yang dipakai DlgPasien saat memilih alamat dengan panah atas). Pasien hanya menyimpan nama wilayah
 * (kd_kel dkk. adalah nomor urut), jadi nama dicocokkan berjenjang : kelurahan dicari di dalam kecamatannya,
 * kecamatan di dalam kabupatennya, sehingga nama kembar antar daerah tidak tertukar.
 * File dibaca sekali lalu disimpan di memori. Tidak menyentuh database, aman di background.
 */
public class WilayahIyem {
    private static Map<String,String> propinsi,kabupaten,kabupatenPendek,kecamatan,kelurahan;
    private static boolean gagalBaca=false;
    /** Daftar wilayah per tingkat (0 propinsi, 1 kabupaten, 2 kecamatan, 3 kelurahan) untuk pencarian autocomplete. */
    private static List<List<Wilayah>> daftarTingkat;
    private static List<Map<String,List<Wilayah>>> anakTingkat;
    private static List<Map<String,Wilayah>> idTingkat;

    /** Satu baris wilayah : kode BPS, kode induknya, nama, dan nama tanpa tanda baca untuk pencocokan. */
    public static class Wilayah {
        public final String id,induk,nama,kunci;
        Wilayah(String id,String induk,String nama){
            this.id=id;
            this.induk=induk;
            this.nama=nama;
            this.kunci=huruf(nama);
        }
    }

    /** Memuat file referensi di thread latar supaya pencarian pertama tidak menunggu. */
    public static void muatLatar(){
        Thread t=new Thread(new Runnable(){
            @Override
            public void run(){
                muat();
            }
        },"muat-wilayah-iyem");
        t.setDaemon(true);
        t.start();
    }

    /** @return true bila file referensi sudah selesai dimuat (pencarian tidak memblokir UI). */
    public static boolean siap(){
        return daftarTingkat!=null;
    }

    /**
     * Mencari wilayah pada satu tingkat berdasarkan sebagian nama.
     * @param tingkat 0 propinsi, 1 kabupaten, 2 kecamatan, 3 kelurahan
     * @param induk kode induk (kosong/null = cari di semua induk)
     * @param kata sebagian nama; kosong = tampilkan awal daftar
     * @return maksimal {@code maks} hasil, yang diawali kata didahulukan
     */
    public static List<Wilayah> cari(int tingkat,String induk,String kata,int maks){
        List<Wilayah> hasil=new ArrayList<>();
        if(!siap()){
            return hasil;
        }
        List<Wilayah> sumber=(induk==null||induk.equals(""))?daftarTingkat.get(tingkat):anakTingkat.get(tingkat).get(induk);
        if(sumber==null){
            return hasil;
        }
        String k=huruf(kata);
        List<Wilayah> awal=new ArrayList<>(),tengah=new ArrayList<>();
        for(Wilayah w:sumber){
            if(k.equals("")||w.kunci.startsWith(k)||(tingkat==1&&tanpaAwalan(w.nama).startsWith(k))){
                awal.add(w);
                if(awal.size()>=maks){
                    return awal;
                }
            }else if(tengah.size()<maks&&w.kunci.contains(k)){
                tengah.add(w);
            }
        }
        for(Wilayah w:tengah){
            if(awal.size()>=maks){
                break;
            }
            awal.add(w);
        }
        return awal;
    }

    /** @return wilayah menurut kode BPS pada tingkat tsb, null bila tidak ada. */
    public static Wilayah dariId(int tingkat,String id){
        return (!siap()||id==null)?null:idTingkat.get(tingkat).get(id);
    }

    /**
     * Mencari kode BPS dari nama bertingkat sampai tingkat tertentu (mis. propinsi+kabupaten saja).
     * @param nama nama wilayah tingkat 0..tingkat
     * @return kode BPS wilayah pada tingkat tsb, null bila ada yang tidak ditemukan
     */
    public static String kodeSampai(int tingkat,String[] nama){
        if(!muat()){
            return null;
        }
        String id=propinsi.get(huruf(nama[0]));
        if(tingkat>=1&&id!=null){
            String kab=kabupaten.get(id+"|"+namaKabupaten(nama[1]));
            id=(kab!=null)?kab:kabupatenPendek.get(id+"|"+tanpaAwalan(nama[1]));
            if(id!=null&&id.equals("")){
                id=null;
            }
        }
        if(tingkat>=2&&id!=null){
            id=kecamatan.get(id+"|"+huruf(nama[2]));
        }
        if(tingkat>=3&&id!=null){
            id=kelurahan.get(id+"|"+huruf(nama[3]));
        }
        return id;
    }

    /** @return kode BPS {provinsi,kabupaten,kecamatan,kelurahan}, null bila salah satu tidak ditemukan. */
    public static String[] kodeBps(String nmPropinsi,String nmKabupaten,String nmKecamatan,String nmKelurahan){
        if(!muat()){
            return null;
        }
        String prop=propinsi.get(huruf(nmPropinsi));
        if(prop==null){
            return null;
        }
        //"KABUPATEN TULUNGAGUNG" dicocokkan utuh dulu, baru tanpa awalan ("TULUNGAGUNG") bila tidak kembar
        String kab=kabupaten.get(prop+"|"+namaKabupaten(nmKabupaten));
        if(kab==null){
            kab=kabupatenPendek.get(prop+"|"+tanpaAwalan(nmKabupaten));
        }
        if((kab==null)||kab.equals("")){
            return null;
        }
        String kec=kecamatan.get(kab+"|"+huruf(nmKecamatan));
        if(kec==null){
            return null;
        }
        String kel=kelurahan.get(kec+"|"+huruf(nmKelurahan));
        if(kel==null){
            return null;
        }
        return new String[]{prop,kab,kec,kel};
    }

    private static synchronized boolean muat(){
        if(kelurahan!=null){
            return true;
        }else if(gagalBaca){
            return false;
        }
        try{
            ObjectMapper mapper=new ObjectMapper();
            Map<String,String> prop=new HashMap<>(),kab=new HashMap<>(),kabPendek=new HashMap<>(),kec=new HashMap<>(),kel=new HashMap<>();
            List<List<Wilayah>> daftar=new ArrayList<>();
            List<Map<String,List<Wilayah>>> anak=new ArrayList<>();
            List<Map<String,Wilayah>> perId=new ArrayList<>();
            for(int i=0;i<4;i++){
                daftar.add(new ArrayList<Wilayah>());
                anak.add(new HashMap<String,List<Wilayah>>());
                perId.add(new HashMap<String,Wilayah>());
            }
            for(JsonNode x:mapper.readTree(new File("./cache/propinsi.iyem")).path("propinsi")){
                prop.put(huruf(x.path("nama").asText()),x.path("id").asText());
                simpan(daftar,anak,perId,0,x.path("id").asText(),"",x.path("nama").asText());
            }
            for(JsonNode x:mapper.readTree(new File("./cache/kabupaten.iyem")).path("kabupaten")){
                String induk=x.path("id_propinsi").asText(),id=x.path("id").asText();
                kab.put(induk+"|"+namaKabupaten(x.path("nama").asText()),id);
                simpan(daftar,anak,perId,1,id,induk,x.path("nama").asText());
                String pendek=induk+"|"+tanpaAwalan(x.path("nama").asText());
                //kabupaten dan kota bernama sama (mis. Kab. Malang dan Kota Malang) : tanpa awalan tidak bisa dipakai
                kabPendek.put(pendek,kabPendek.containsKey(pendek)?"":id);
            }
            for(JsonNode x:mapper.readTree(new File("./cache/kecamatan.iyem")).path("kecamatan")){
                kec.putIfAbsent(x.path("id_kabupaten").asText()+"|"+huruf(x.path("nama").asText()),x.path("id").asText());
                simpan(daftar,anak,perId,2,x.path("id").asText(),x.path("id_kabupaten").asText(),x.path("nama").asText());
            }
            for(JsonNode x:mapper.readTree(new File("./cache/kelurahan.iyem")).path("kelurahan")){
                kel.putIfAbsent(x.path("id_kecamatan").asText()+"|"+huruf(x.path("nama").asText()),x.path("id").asText());
                simpan(daftar,anak,perId,3,x.path("id").asText(),x.path("id_kecamatan").asText(),x.path("nama").asText());
            }
            propinsi=prop;
            kabupaten=kab;
            kabupatenPendek=kabPendek;
            kecamatan=kec;
            kelurahan=kel;
            anakTingkat=anak;
            idTingkat=perId;
            daftarTingkat=daftar;//terakhir : siap() true hanya setelah semua struktur terisi
            return true;
        }catch(Exception e){
            gagalBaca=true;
            System.out.println("IndikatorIHS: referensi wilayah cache/*.iyem tidak bisa dibaca : "+e);
            return false;
        }
    }

    private static void simpan(List<List<Wilayah>> daftar,List<Map<String,List<Wilayah>>> anak,List<Map<String,Wilayah>> perId,
            int tingkat,String id,String induk,String nama){
        Wilayah w=new Wilayah(id,induk,nama.trim());
        daftar.get(tingkat).add(w);
        perId.get(tingkat).put(id,w);
        List<Wilayah> l=anak.get(tingkat).get(induk);
        if(l==null){
            l=new ArrayList<>();
            anak.get(tingkat).put(induk,l);
        }
        l.add(w);
    }

    /** Huruf besar dan angka saja, supaya beda spasi/tanda baca tetap cocok. */
    private static String huruf(String nama){
        return nama==null?"":nama.toUpperCase().replaceAll("[^A-Z0-9]","");
    }

    private static String namaKabupaten(String nama){
        return huruf(nama==null?"":nama.toUpperCase().trim().replaceAll("^KAB\\.?\\s+","KABUPATEN "));
    }

    private static String tanpaAwalan(String nama){
        return huruf(nama==null?"":nama.toUpperCase().trim().replaceAll("^(KABUPATEN|KAB\\.?|KOTA)\\s*",""));
    }
}
