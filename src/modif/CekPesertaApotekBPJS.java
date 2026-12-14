package modif;

import bridging.ApiBPJS;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fungsi.koneksiDB;
import java.awt.Component;
import javax.swing.JOptionPane;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;

/**
 * Cek status kepesertaan BPJS (VClaim /Peserta/nokartu) sebelum resep dikirim ke Apotek Online BPJS.
 * Request dan response dicatat ke LogApotekBPJS (Ctrl+Shift+L).
 */
public class CekPesertaApotekBPJS {
    private static final String AKTIF="0";

    /**
     * @param tanggal tanggal pelayanan resep, yyyy-MM-dd
     * @return true bila resep boleh dikirim: peserta aktif, atau status tidak bisa diperiksa dan petugas memilih lanjut
     */
    public static boolean bolehKirim(Component induk,String nokartu,String tanggal){
        String gagal="";
        try {
            ApiBPJS api=new ApiBPJS();
            HttpHeaders headers=new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.add("X-Cons-ID",koneksiDB.CONSIDAPIBPJS());
            String utc=String.valueOf(api.GetUTCdatetimeAsString());
            headers.add("X-Timestamp",utc);
            headers.add("X-Signature",api.getHmac(utc));
            headers.add("user_key",koneksiDB.USERKEYAPIBPJS());
            String url=koneksiDB.URLAPIBPJS()+"/Peserta/nokartu/"+nokartu.trim()+"/tglSEP/"+tanggal;
            long mulai=System.currentTimeMillis();
            ObjectMapper mapper=new ObjectMapper();
            JsonNode root=mapper.readTree(api.getRest().exchange(url,HttpMethod.GET,new HttpEntity(headers),String.class).getBody());
            JsonNode meta=root.path("metaData");
            String isi="";
            if(meta.path("code").asText().equals("200")){
                isi=api.Decrypt(root.path("response").asText(),utc);
            }
            LogApotekBPJS.catat("GET",url,"",meta.toString()+isi,System.currentTimeMillis()-mulai);
            if(isi.equals("")){
                gagal=meta.path("message").asText();
            }else{
                JsonNode peserta=mapper.readTree(isi).path("peserta");
                String kode=peserta.path("statusPeserta").path("kode").asText();
                if(kode.equals(AKTIF)){
                    return true;
                }else if(!kode.equals("")){
                    JOptionPane.showMessageDialog(induk,"Resep tidak dikirim ke Apotek Online BPJS, peserta tidak aktif."+
                        "\n\nNo.Kartu : "+nokartu.trim()+"\nNama : "+peserta.path("nama").asText()+
                        "\nStatus : "+peserta.path("statusPeserta").path("keterangan").asText());
                    return false;
                }
                gagal="Status peserta tidak ada di jawaban BPJS";
            }
        } catch (Exception e) {
            System.out.println("Notifikasi : "+e);
            gagal=e.toString().contains("UnknownHostException")?"Koneksi ke server BPJS terputus":"Server VClaim BPJS tidak menjawab dengan benar";
        }
        return JOptionPane.showConfirmDialog(induk,"Status kepesertaan "+nokartu.trim()+" tidak bisa diperiksa :\n"+gagal+
            "\n\nTetap kirim resep ke Apotek Online BPJS ?","Konfirmasi",JOptionPane.YES_NO_OPTION)==JOptionPane.YES_OPTION;
    }
}
