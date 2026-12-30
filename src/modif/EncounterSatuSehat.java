package modif;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Kirim Encounter kunjungan ke SATUSEHAT dengan batas waktu koneksi 5 detik dan baca 8 detik.
 * Tidak menyentuh database, sehingga aman dijalankan di background.
 */
public class EncounterSatuSehat {
    private static final int BATAS_KONEKSI=5000,BATAS_BACA=8000;
    private static final String SISTEM_NIK="https://fhir.kemkes.go.id/id/nik|",
                                SISTEM_NIK_IBU="https://fhir.kemkes.go.id/id/nik-ibu";
    private final ObjectMapper mapper=new ObjectMapper();
    private final String urlAuth,urlFhir,clientId,secretKey,idOrganisasi;
    private String token="";
    private long tokenKedaluwarsa=0;
    //IHS pasien yang sudah ditemukan, supaya tidak dicari ulang saat kirim Encounter
    private final Map<String,String> ihsDitemukan=new ConcurrentHashMap<>();
    private final Map<String,String> ihsDokterDitemukan=new ConcurrentHashMap<>();
    //master wilayah SATUSEHAT per alamat permintaan, isinya jarang berubah
    private final Map<String,JsonNode> masterWilayah=new ConcurrentHashMap<>();

    /** Data kunjungan yang sudah dibaca dari database. */
    public static class Kunjungan {
        public String noRawat="",noRm="",nmPasien="",nikPasien="",kdDokter="",nmDokter="",nikDokter="",
                      kdPoli="",nmPoli="",idLokasi="";
        //IHS yang sudah tersimpan (bayi terdaftar dengan NIK ibu), dipakai tanpa mencari lewat NIK
        public String ihsPasien="";
        //waktu mulai kunjungan (yyyy-MM-ddTHH:mm:ss+07:00); kosong = saat dikirim. Diisi saat kirim ulang di hari lain.
        public String waktuMulai="";
        //true : Encounter rawat inap (kelas IMP), dipakai bayi Ranap Gabung. false : AMB / EMER (IGDK)
        public boolean rawatInap=false;
        //poli penunjang tanpa dokter : kandidat praktisi lain {nama,NIK}, dicoba bila NIK dokter tidak dikenal SATUSEHAT
        public final List<String[]> cadanganDokter=new ArrayList<>();
    }

    /**
     * Data pasien yang didaftarkan ke SATUSEHAT (POST /Patient). nik terisi : pasien dengan NIK sendiri.
     * nik kosong : bayi < 1 tahun memakai nikIbu, namaIbu dan kelahiranKe. tglLahir yyyy-MM-dd, jk L/P.
     */
    public static class PasienBaru {
        public String nama="",tglLahir="",jk="",alamat="",nik="",nikIbu="",namaIbu="";
        //kode wilayah Kemendagri : provinsi 2 digit, kabupaten/kota 4, kecamatan 6, kelurahan/desa 10
        public String kdProvinsi="",kdKota="",kdKecamatan="",kdKelurahan="";
        public int kelahiranKe=1;
        //data rekam medis ibu bayi bila ada, dipakai saat ibu harus didaftarkan lebih dulu
        public PasienBaru ibu=null;
    }

    /** Ditolak SATUSEHAT karena datanya, bukan karena sambungan. */
    public static class DataDitolak extends Exception {
        public DataDitolak(String pesan){
            super(pesan);
        }
    }

    /** Hasil kirim. gangguan=true berarti sambungan/server bermasalah, bukan kesalahan data. */
    public static class Hasil {
        public final String idEncounter,pesan;
        public final boolean gangguan;
        private Hasil(String idEncounter,String pesan,boolean gangguan){
            this.idEncounter=idEncounter;
            this.pesan=pesan;
            this.gangguan=gangguan;
        }
        public static Hasil terbit(String id){ return new Hasil(id,"",false); }
        public static Hasil salahData(String pesan){ return new Hasil("",pesan,false); }
        public static Hasil gagalSambung(String pesan){ return new Hasil("",pesan,true); }
        public boolean isTerbit(){ return !idEncounter.equals(""); }
    }

    private static class Jawaban {
        int kode;
        String isi="";
    }

    public EncounterSatuSehat(String urlAuth,String urlFhir,String clientId,String secretKey,String idOrganisasi){
        this.urlAuth=urlAuth;
        this.urlFhir=urlFhir;
        this.clientId=clientId;
        this.secretKey=secretKey;
        this.idOrganisasi=idOrganisasi;
    }

    /**
     * Syarat Encounter selain IHS pasien yang bisa diperiksa tanpa SATUSEHAT : dokter, NIK dokter, dan
     * pemetaan lokasi unit. @return pesan kekurangan pertama, kosong bila lengkap.
     */
    public static String syaratKurang(Kunjungan k){
        if(k.kdDokter.trim().equals("")||k.kdDokter.trim().equals("-")){
            return "Dokter registrasi belum dipilih (masih \"-\"). Ganti dokter di registrasi.";
        }else if(!k.nikDokter.trim().matches("\\d{16}")){
            return "NIK dokter "+k.nmDokter+" kosong atau bukan 16 digit. Laporkan ke IT.";
        }else if(k.idLokasi.trim().equals("")){
            return "Unit "+k.nmPoli+" belum dipetakan ke Lokasi SATUSEHAT. Laporkan ke IT.";
        }
        return "";
    }

    /** true bila setting SATUSEHAT di PC ini lengkap. */
    public boolean settingLengkap(){
        return !(urlFhir.equals("")||urlAuth.equals("")||idOrganisasi.equals(""));
    }

    /**
     * IHS dokter (Practitioner) dari NIK, kosong bila tidak ditemukan. Hasil yang ditemukan disimpan selama
     * aplikasi berjalan. Gagal sambung dilempar sebagai IOException.
     */
    public String cariIhsDokter(String nik) throws IOException {
        String ihs=ihsDokterDitemukan.get(nik);
        if(ihs!=null){
            return ihs;
        }
        Jawaban j=panggil("GET",urlFhir+"/Practitioner?identifier="+URLEncoder.encode(SISTEM_NIK+nik,"UTF-8"),null);
        if(j.kode!=200){
            throw new IOException("Cari IHS dokter gagal, HTTP "+j.kode);
        }
        ihs=idPertama(j.isi);
        if(!ihs.equals("")){
            ihsDokterDitemukan.put(nik,ihs);
        }
        return ihs;
    }

    public Hasil kirim(Kunjungan k){
        boolean adaIhs=!k.ihsPasien.trim().equals("");
        String kurang=syaratKurang(k);
        if(!adaIhs&&!k.nikPasien.trim().matches("\\d{16}")){
            return Hasil.salahData("NIK pasien kosong atau bukan 16 digit. Perbaiki di data pasien.");
        }else if(!kurang.equals("")){
            return Hasil.salahData(kurang);
        }else if(!settingLengkap()){
            return Hasil.gagalSambung("Setting SATUSEHAT di PC ini belum lengkap.");
        }
        try{
            String ihsPasien=adaIhs?k.ihsPasien.trim():cariIhsPasien(k.nikPasien.trim());
            if(ihsPasien.equals("")){
                return Hasil.salahData("NIK pasien "+k.nikPasien.trim()+" tidak ditemukan di SATUSEHAT. Cocokkan dengan KTP.");
            }
            //bila kunjungan ini pernah terkirim (mis. jawaban server terlambat), pakai yang sudah ada
            String lama=cariEncounter(ihsPasien,k.noRawat);
            if(!lama.equals("")){
                return Hasil.terbit(lama);
            }
            String ihsDokter;
            try{
                ihsDokter=cariIhsDokter(k.nikDokter.trim());
                for(int i=0;ihsDokter.equals("")&&i<k.cadanganDokter.size();i++){
                    ihsDokter=cariIhsDokter(k.cadanganDokter.get(i)[1].trim());
                    if(!ihsDokter.equals("")){
                        k.nmDokter=k.cadanganDokter.get(i)[0];
                        k.nikDokter=k.cadanganDokter.get(i)[1];
                    }
                }
            }catch(IOException e){
                return Hasil.gagalSambung(e.getMessage()+".");
            }
            if(ihsDokter.equals("")){
                return Hasil.salahData("NIK dokter "+k.nmDokter+" tidak ditemukan di SATUSEHAT. Laporkan ke IT.");
            }
            Jawaban j=panggil("POST",urlFhir+"/Encounter",susunEncounter(k,ihsPasien,ihsDokter,k.waktuMulai.equals("")?waktuSekarang():k.waktuMulai));
            String id=mapper.readTree(j.isi.equals("")?"{}":j.isi).path("id").asText();
            if((j.kode==200||j.kode==201)&&!id.equals("")){
                return Hasil.terbit(id);
            }
            System.out.println("EncounterTPP: POST Encounter "+k.noRawat+" HTTP "+j.kode+" : "+j.isi);
            if(j.kode==400||j.kode==422){
                return Hasil.salahData("Data kunjungan ditolak SATUSEHAT (HTTP "+j.kode+"). Laporkan ke IT.");
            }
            return Hasil.gagalSambung("Kirim Encounter gagal (HTTP "+j.kode+").");
        }catch(Exception e){
            System.out.println("Notifikasi : "+e);
            return Hasil.gagalSambung("Tidak bisa menghubungi SATUSEHAT ("+e.getClass().getSimpleName()+").");
        }
    }

    /** IHS pasien dari NIK, kosong bila tidak ditemukan. Gagal sambung dilempar sebagai IOException. */
    public String cariIhsPasien(String nik) throws IOException {
        String ihs=ihsDitemukan.get(nik);
        if(ihs!=null){
            return ihs;
        }
        Jawaban j=panggil("GET",urlFhir+"/Patient?identifier="+URLEncoder.encode(SISTEM_NIK+nik,"UTF-8"),null);
        if(j.kode!=200){
            throw new IOException("Cari IHS pasien gagal, HTTP "+j.kode);
        }
        ihs=idPertama(j.isi);
        if(!ihs.equals("")){
            ihsDitemukan.put(nik,ihs);
        }
        return ihs;
    }

    /**
     * IHS bayi yang sudah terdaftar dengan NIK ibu, dicocokkan tanggal lahir dan urutan kelahiran.
     * Hasil pencarian SATUSEHAT tidak memuat jenis kelamin, sehingga jenis kelamin hanya dicek bila ada.
     */
    public String cariIhsBayi(PasienBaru b) throws IOException {
        Jawaban j=panggil("GET",urlFhir+"/Patient?identifier="+URLEncoder.encode(SISTEM_NIK_IBU+"|"+b.nikIbu,"UTF-8")
                +"&birthdate="+URLEncoder.encode(b.tglLahir,"UTF-8"),null);
        if(j.kode==404){
            return ""; //NIK ibu belum dikenal SATUSEHAT, sama artinya dengan bayi belum terdaftar
        }
        if(j.kode!=200){
            throw new IOException("Cari IHS bayi gagal, HTTP "+j.kode);
        }
        for(JsonNode daftar:mapper.readTree(j.isi).path("entry")){
            JsonNode bayi=daftar.path("resource");
            if(bayi.path("birthDate").asText().equals(b.tglLahir)
                    &&(!bayi.has("gender")||bayi.path("gender").asText().equals(gender(b.jk)))
                    &&(!bayi.has("multipleBirthInteger")||bayi.path("multipleBirthInteger").asInt()==b.kelahiranKe
                        //anak tunggal ada yang didaftarkan dengan 0
                        ||(b.kelahiranKe==1&&bayi.path("multipleBirthInteger").asInt()==0))){
                return bayi.path("id").asText();
            }
        }
        return "";
    }

    /**
     * Mendaftarkan pasien ke SATUSEHAT (POST /Patient), dengan identifier NIK pasien, atau NIK ibu untuk bayi.
     * @return IHS pasien. Penolakan data dilempar sebagai DataDitolak, gagal sambung sebagai IOException.
     */
    public String daftarPasien(PasienBaru b) throws IOException,DataDitolak {
        boolean bayi=b.nik.equals("");
        ObjectNode akar=mapper.createObjectNode();
        akar.put("resourceType","Patient");
        akar.putObject("meta").putArray("profile").add("https://fhir.kemkes.go.id/r4/StructureDefinition/Patient");
        akar.putArray("identifier").addObject().put("use","official")
            .put("system",bayi?SISTEM_NIK_IBU:SISTEM_NIK.substring(0,SISTEM_NIK.length()-1)).put("value",bayi?b.nikIbu:b.nik);
        akar.put("active",true);
        akar.putArray("name").addObject().put("use","official").put("text",bersihkanNama(b.nama));
        akar.put("gender",gender(b.jk));
        akar.put("birthDate",b.tglLahir);
        akar.put("deceasedBoolean",false);
        ObjectNode alamat=akar.putArray("address").addObject();
        alamat.put("use","home");
        alamat.putArray("line").add(b.alamat.trim().equals("")?"-":b.alamat.trim());
        alamat.put("country","ID");
        ArrayNode wilayah=alamat.putArray("extension").addObject()
            .put("url","https://fhir.kemkes.go.id/r4/StructureDefinition/administrativeCode").putArray("extension");
        wilayah.addObject().put("url","province").put("valueCode",b.kdProvinsi);
        wilayah.addObject().put("url","city").put("valueCode",b.kdKota);
        wilayah.addObject().put("url","district").put("valueCode",b.kdKecamatan);
        wilayah.addObject().put("url","village").put("valueCode",b.kdKelurahan);
        //wajib diisi SATUSEHAT juga untuk pasien dewasa, 0 = bukan kelahiran kembar
        akar.put("multipleBirthInteger",bayi?b.kelahiranKe:0);
        if(bayi){
            ObjectNode kontak=akar.putArray("contact").addObject();
            kontak.putArray("relationship").addObject().putArray("coding").addObject()
                .put("system","http://terminology.hl7.org/CodeSystem/v2-0131").put("code","C");
            kontak.putObject("name").put("use","official").put("text",bersihkanNama(b.namaIbu));
        }
        ObjectNode bahasa=akar.putArray("communication").addObject();
        bahasa.putObject("language").put("text","Indonesian").putArray("coding").addObject()
            .put("system","urn:ietf:bcp:47").put("code","id-ID").put("display","Indonesian");
        bahasa.put("preferred",true);
        akar.putArray("extension").addObject().put("url","https://fhir.kemkes.go.id/r4/StructureDefinition/citizenshipStatus").put("valueCode","WNI");
        Jawaban j=panggil("POST",urlFhir+"/Patient",akar.toString());
        JsonNode isi=mapper.readTree(j.isi.equals("")?"{}":j.isi);
        //id pada OperationOutcome bukan IHS
        String ihs=teks(isi.path("data").path("patient_id"),
                isi.path("resourceType").asText().equals("OperationOutcome")?"":isi.path("id").asText());
        if(j.kode==200||j.kode==201){
            //SATUSEHAT sering menjawab sukses tanpa nomor IHS (aturan consent/privacy) : ambil lewat pencarian
            for(int coba=0;ihs.equals("")&&coba<3;coba++){
                if(coba>0){
                    jeda();
                }
                ihs=bayi?cariIhsBayi(b):cariIhsPasien(b.nik);
            }
            if(!ihs.equals("")){
                return ihs;
            }
        }
        System.out.println("IndikatorIHS: POST Patient "+(bayi?"bayi":"NIK")+" HTTP "+j.kode+" : "+j.isi);
        if(j.kode>=400&&j.kode<500&&j.kode!=401&&j.kode!=429){
            String pesan=teks(isi.path("message"),isi.path("issue").path(0).path("details").path("text").asText());
            if(pesan.toLowerCase().contains("nama")&&pesan.toLowerCase().contains("sesuai")){
                throw new DataDitolak("NIK terdaftar di Dukcapil, tetapi ejaan nama berbeda dengan KTP.\nSamakan nama sesuai KTP lalu coba lagi.");
            }
            throw new DataDitolak("Data "+(bayi?"bayi":"pasien")+" ditolak SATUSEHAT (HTTP "+j.kode+")"+(pesan.equals("")?".":" : "+pesan)
                    +(bayi&&lewat60Hari(b.tglLahir)?"\n\nBayi sudah berumur lebih dari 60 hari. Tanpa NIK anak, IHS tidak bisa diterbitkan."
                    +"\nKlik Request Otorisasi (alasan : bayi > 60 hari belum punya NIK), pelayanan tetap dilanjutkan."
                    +"\nMinta orang tua segera mengurus KK/NIK anak ke Dukcapil.":""));
        }
        throw new IOException("Daftar pasien gagal, HTTP "+j.kode);
    }

    /**
     * Ibu bayi harus sudah ada di SATUSEHAT sebelum bayi didaftarkan dengan NIK ibu. Bila belum, ibu didaftarkan
     * memakai rekam medis ibu ({@link PasienBaru#ibu}); cadangannya Nama Ibu, tgl lahir dari NIK, dan alamat bayi
     * (kode wilayah bayi sudah harus terisi).
     * @return true bila ibu baru saja didaftarkan.
     */
    public boolean daftarIbuBilaBelum(PasienBaru bayi) throws IOException,DataDitolak {
        if(!cariIhsPasien(bayi.nikIbu).equals("")){
            return false;
        }
        //data rekam medis ibu dicoba lebih dulu, lalu Nama Ibu di data bayi dengan alamat bayi
        DataDitolak ditolak=null;
        for(PasienBaru ibu:calonIbu(bayi)){
            try{
                daftarPasien(ibu);
                return true;
            }catch(DataDitolak e){
                if(ditolak==null){
                    ditolak=e;
                }
            }
        }
        if(ditolak!=null){
            throw new DataDitolak("Pendaftaran ibu ditolak SATUSEHAT.\n"+ditolak.getMessage());
        }
        if(tglLahirIbu(bayi.nikIbu).equals("")){
            throw new DataDitolak("NIK ibu "+bayi.nikIbu+" bukan NIK perempuan yang wajar. Cocokkan dengan KTP/KK ibu.");
        }
        throw new DataDitolak("Ibu belum terdaftar di SATUSEHAT dan Nama Ibu di data bayi masih kosong. Isi Nama Ibu sesuai KTP.");
    }

    /** Data ibu yang layak dikirim, urut prioritas. Isian rekam medis ibu yang kosong dilengkapi dari data bayi. */
    private static List<PasienBaru> calonIbu(PasienBaru bayi){
        List<PasienBaru> daftar=new ArrayList<>();
        PasienBaru[] sumber={bayi.ibu,null};
        for(PasienBaru rekam:sumber){
            PasienBaru ibu=new PasienBaru();
            ibu.nik=bayi.nikIbu;
            ibu.jk="P";
            ibu.nama=bersihkanNama(rekam==null?bayi.namaIbu:rekam.nama);
            ibu.tglLahir=(rekam!=null&&rekam.tglLahir.length()==10)?rekam.tglLahir:tglLahirIbu(bayi.nikIbu);
            ibu.alamat=(rekam!=null&&!rekam.alamat.trim().equals(""))?rekam.alamat:bayi.alamat;
            PasienBaru wilayah=(rekam!=null&&!rekam.kdKelurahan.equals(""))?rekam:bayi;
            ibu.kdProvinsi=wilayah.kdProvinsi;
            ibu.kdKota=wilayah.kdKota;
            ibu.kdKecamatan=wilayah.kdKecamatan;
            ibu.kdKelurahan=wilayah.kdKelurahan;
            boolean sama=!daftar.isEmpty()&&daftar.get(0).nama.equalsIgnoreCase(ibu.nama)&&daftar.get(0).tglLahir.equals(ibu.tglLahir);
            if(!sama&&!ibu.nama.equals("")&&!ibu.nama.equals("-")&&!ibu.tglLahir.equals("")){
                daftar.add(ibu);
            }
        }
        return daftar;
    }

    /** Tgl lahir (yyyy-MM-dd) dari digit 7-12 NIK perempuan (tanggal ditambah 40), kosong bila tidak wajar. */
    static String tglLahirIbu(String nik){
        if(!nik.matches("\\d{16}")){
            return "";
        }
        int tanggal=Integer.parseInt(nik.substring(6,8))-40,bulan=Integer.parseInt(nik.substring(8,10)),tahun=Integer.parseInt(nik.substring(10,12));
        tahun+=tahun<=Calendar.getInstance().get(Calendar.YEAR)%100?2000:1900;
        SimpleDateFormat format=new SimpleDateFormat("yyyy-MM-dd");
        format.setLenient(false);
        String hasil=String.format("%04d-%02d-%02d",tahun,bulan,tanggal);
        try{
            format.parse(hasil);
            return hasil;
        }catch(ParseException e){
            return "";
        }
    }

    /** Nama tanpa catatan dalam kurung dan gelar sesudah koma, agar cocok dengan Dukcapil. */
    static String bersihkanNama(String nama){
        String hasil=nama.replaceAll("\\([^)]*\\)"," ").replaceAll(",.*$","").replaceAll("\\s+"," ").trim();
        return hasil.equals("")?nama.trim():hasil;
    }

    /** true bila umur dari tgl lahir (yyyy-MM-dd) sampai hari ini lebih dari 60 hari. */
    static boolean lewat60Hari(String tglLahir){
        try{
            return System.currentTimeMillis()-new SimpleDateFormat("yyyy-MM-dd").parse(tglLahir).getTime()>61L*24*60*60*1000;
        }catch(ParseException e){
            return false;
        }
    }

    private static void jeda(){
        try{
            Thread.sleep(1000);
        }catch(InterruptedException e){
            Thread.currentThread().interrupt();
        }
    }

    /** Teks node, atau cadangan bila node tidak ada/kosong (asText dengan nilai default tidak ada di jackson 2.2). */
    private static String teks(JsonNode node,String cadangan){
        String isi=node.isMissingNode()||node.isNull()?"":node.asText();
        return isi.equals("")?cadangan:isi;
    }

    /**
     * Menerjemahkan kode BPS {provinsi,kabupaten,kecamatan,kelurahan} ke kode Kemendagri lewat master wilayah
     * SATUSEHAT (/masterdata/v1, berisi kode Kemendagri beserta bps_code-nya).
     * @return kode Kemendagri, null bila salah satu tingkat tidak ada padanannya. Gagal sambung dilempar sebagai IOException.
     */
    public String[] kodeKemendagri(String[] bps) throws IOException {
        String prov=kodeMaster("provinces",bps[0]);
        String kota=prov.equals("")?"":kodeMaster("cities?province_codes="+prov,bps[1]);
        String kec=kota.equals("")?"":kodeMaster("districts?city_codes="+kota,bps[2]);
        String kel=kec.equals("")?"":kodeMaster("sub-districts?district_codes="+kec,bps[3]);
        return kel.equals("")?null:new String[]{prov,kota,kec,kel};
    }

    private String kodeMaster(String jalur,String kodeBps) throws IOException {
        JsonNode data=masterWilayah.get(jalur);
        if(data==null){
            Jawaban j=panggil("GET",urlFhir.replaceAll("/fhir-r4/v1/?$","")+"/masterdata/v1/"+jalur,null);
            if(j.kode!=200){
                throw new IOException("Master wilayah SATUSEHAT gagal, HTTP "+j.kode);
            }
            data=mapper.readTree(j.isi).path("data");
            masterWilayah.put(jalur,data);
        }
        for(JsonNode wilayah:data){
            if(wilayah.path("bps_code").asText().equals(kodeBps)){
                return wilayah.path("code").asText();
            }
        }
        return "";
    }

    private static String gender(String jk){
        return jk.equals("P")?"female":"male";
    }

    private String idPertama(String isi) throws IOException {
        for(JsonNode daftar:mapper.readTree(isi).path("entry")){
            return daftar.path("resource").path("id").asText();
        }
        return "";
    }

    private String cariEncounter(String ihsPasien,String noRawat) throws IOException {
        Jawaban j=panggil("GET",urlFhir+"/Encounter?subject="+ihsPasien,null);
        if(j.kode==200){
            for(JsonNode daftar:mapper.readTree(j.isi).path("entry")){
                for(JsonNode identitas:daftar.path("resource").path("identifier")){
                    if(identitas.path("value").asText().equals(noRawat)){
                        return daftar.path("resource").path("id").asText();
                    }
                }
            }
        }
        return "";
    }

    private String waktuSekarang(){
        return new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'+07:00'").format(new Date());
    }

    private String susunEncounter(Kunjungan k,String ihsPasien,String ihsDokter,String waktu){
        boolean igd=k.kdPoli.equals("IGDK");
        ObjectNode akar=mapper.createObjectNode();
        akar.put("resourceType","Encounter");
        akar.put("status","arrived");
        akar.putObject("class").put("system","http://terminology.hl7.org/CodeSystem/v3-ActCode")
            .put("code",k.rawatInap?"IMP":(igd?"EMER":"AMB")).put("display",k.rawatInap?"inpatient encounter":(igd?"emergency":"ambulatory"));
        akar.putObject("subject").put("reference","Patient/"+ihsPasien).put("display",k.nmPasien);
        ObjectNode peserta=akar.putArray("participant").addObject();
        ArrayNode coding=peserta.putArray("type").addObject().putArray("coding");
        coding.addObject().put("system","http://terminology.hl7.org/CodeSystem/v3-ParticipationType").put("code","ATND").put("display","attender");
        peserta.putObject("individual").put("reference","Practitioner/"+ihsDokter).put("display",k.nmDokter);
        akar.putObject("period").put("start",waktu);
        akar.putArray("location").addObject().putObject("location").put("reference","Location/"+k.idLokasi).put("display",k.nmPoli);
        ObjectNode riwayat=akar.putArray("statusHistory").addObject();
        riwayat.put("status","arrived");
        riwayat.putObject("period").put("start",waktu);
        akar.putObject("serviceProvider").put("reference","Organization/"+idOrganisasi);
        akar.putArray("identifier").addObject().put("system","http://sys-ids.kemkes.go.id/encounter/"+idOrganisasi).put("value",k.noRawat);
        return akar.toString();
    }

    /** Token dipakai ulang sampai mendekati kedaluwarsa. */
    private synchronized String token() throws IOException {
        if(token.equals("")||System.currentTimeMillis()>=tokenKedaluwarsa){
            Jawaban j=buka("POST",urlAuth+"/accesstoken?grant_type=client_credentials","application/x-www-form-urlencoded",
                    "client_id="+URLEncoder.encode(clientId,"UTF-8")+"&client_secret="+URLEncoder.encode(secretKey,"UTF-8"),"");
            JsonNode isi=mapper.readTree(j.isi.equals("")?"{}":j.isi);
            if(j.kode!=200||isi.path("access_token").asText().equals("")){
                throw new IOException("Token SATUSEHAT gagal, HTTP "+j.kode);
            }
            token=isi.path("access_token").asText();
            tokenKedaluwarsa=System.currentTimeMillis()+Math.max(0,isi.path("expires_in").asLong(0)-60)*1000;
        }
        return token;
    }

    private Jawaban panggil(String metode,String url,String isi) throws IOException {
        Jawaban j=buka(metode,url,"application/json",isi,token());
        if(j.kode==401){
            token="";
        }
        return j;
    }

    private Jawaban buka(String metode,String url,String jenis,String isi,String bearer) throws IOException {
        HttpURLConnection sambungan=(HttpURLConnection)new URL(url).openConnection();
        try{
            sambungan.setConnectTimeout(BATAS_KONEKSI);
            sambungan.setReadTimeout(BATAS_BACA);
            sambungan.setRequestMethod(metode);
            sambungan.setRequestProperty("Content-Type",jenis);
            if(!bearer.equals("")){
                sambungan.setRequestProperty("Authorization","Bearer "+bearer);
            }
            if(isi!=null){
                sambungan.setDoOutput(true);
                try(OutputStream keluar=sambungan.getOutputStream()){
                    keluar.write(isi.getBytes("UTF-8"));
                }
            }
            Jawaban j=new Jawaban();
            j.kode=sambungan.getResponseCode();
            try(InputStream masuk=j.kode<400?sambungan.getInputStream():sambungan.getErrorStream()){
                if(masuk!=null){
                    ByteArrayOutputStream penampung=new ByteArrayOutputStream();
                    byte[] potongan=new byte[4096];
                    int panjang;
                    while((panjang=masuk.read(potongan))!=-1){
                        penampung.write(potongan,0,panjang);
                    }
                    j.isi=penampung.toString("UTF-8");
                }
            }
            return j;
        }finally{
            sambungan.disconnect();
        }
    }
}
