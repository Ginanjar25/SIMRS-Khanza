package modif;

/** Satu tiket antrean anjungan (side_db.anjungan_antrean_poli). */
public class TiketAnjungan {
    public long id;
    public String tanggal,kddokter,nmdokter,kdpoli,nmpoli,kategori,jalur,carabayar,notiketfo,noreg,norawat,status,jamcetak,norm,meja,sttsregistrasi;

    /** Tiket BPJS wajib memakai cara bayar BPJ. Pasien langsung (kategori -) dilihat dari cara bayarnya. */
    public boolean isBpjs(){
        return "B".equals(kategori)||"BPJS".equals(carabayar);
    }

    /** Tiket sudah punya registrasi (WEBSITE/MJKN dari booking, atau Onsite yang sudah disimpan). */
    public boolean isTerdaftar(){
        return !norawat.equals("");
    }

    /**
     * No.Reg sudah ditentukan tiket (tiket Onsite lama yang me-reserve no_reg, atau tiket Website/MJKN/Booking).
     * Sejak 2026-12-04 tiket Onsite baru tidak me-reserve (no_reg_reserved kosong), No.Reg-nya dari isNumber() DlgReg.
     */
    public boolean isNoRegTetap(){
        return (noreg!=null)&&noreg.trim().matches("[0-9]+");
    }

    /** Tiket Onsite yang masih bisa diregistrasikan. */
    public boolean isBisaDidaftarkan(){
        return jalur.equals("ONSITE")&&!isTerdaftar()&&isMenunggu();
    }

    /** Registrasi tiket masih ada dan tidak batal. */
    public boolean isRegistrasiAktif(){
        return isTerdaftar()&&!norm.equals("")&&!sttsregistrasi.equals("Batal");
    }

    /** Tiket belum dilayani FO. */
    public boolean isMenunggu(){
        return status.equals("MENUNGGU")||status.equals("DIPANGGIL");
    }
}
