package vn.dau.thuvien.core;

/** Checked domain exception; the code is sent to clients in "ERR code message". */
public class ThuVienException extends Exception {
    public enum Ma {
        KHONG_CO_SACH, KHONG_CO_DOC_GIA, HET_SACH, CON_SACH,
        DANG_MUON, KHONG_CO_PHIEU, TRUNG_MA, LENH_SAI
    }

    private final Ma ma;

    public ThuVienException(Ma ma, String thongDiep) {
        super(thongDiep);
        this.ma = ma;
    }

    public Ma ma() { return ma; }
}
