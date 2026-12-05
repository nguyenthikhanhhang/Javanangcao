package vn.dau.thuvien.model;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Loan slip. Identity fields are final; only the return date changes, and it is
 * guarded by the slip's own monitor (synchronized on the slip).
 */
public final class PhieuMuon {
    public static final int PHI_MOT_NGAY = 2000; // VND per overdue day

    private final String ma;
    private final String maSach;
    private final String maDocGia;
    private final LocalDate ngayMuon;
    private final LocalDate hanTra;
    private LocalDate ngayTra; // guarded by this

    public PhieuMuon(String ma, String maSach, String maDocGia,
                     LocalDate ngayMuon, LocalDate hanTra, LocalDate ngayTra) {
        this.ma = ma;
        this.maSach = maSach;
        this.maDocGia = maDocGia;
        this.ngayMuon = ngayMuon;
        this.hanTra = hanTra;
        this.ngayTra = ngayTra;
    }

    public String ma() { return ma; }
    public String maSach() { return maSach; }
    public String maDocGia() { return maDocGia; }
    public LocalDate ngayMuon() { return ngayMuon; }
    public LocalDate hanTra() { return hanTra; }

    public synchronized LocalDate ngayTra() { return ngayTra; }

    public synchronized boolean daTra() { return ngayTra != null; }

    /** Marks the slip returned; fails if it was already returned. */
    public synchronized void datNgayTra(LocalDate ngay) {
        if (ngayTra != null) throw new IllegalStateException("phiếu " + ma + " đã trả");
        ngayTra = ngay;
    }

    public synchronized TrangThaiPhieu trangThai(LocalDate homNay) {
        if (ngayTra != null) return TrangThaiPhieu.DA_TRA;
        return homNay.isAfter(hanTra) ? TrangThaiPhieu.QUA_HAN : TrangThaiPhieu.DANG_MUON;
    }

    /** Overdue days: until the return date, or until today if still borrowed. */
    public synchronized long soNgayTre(LocalDate homNay) {
        LocalDate moc = ngayTra != null ? ngayTra : homNay;
        return Math.max(0, ChronoUnit.DAYS.between(hanTra, moc));
    }

    public long phiTre(LocalDate homNay) { return soNgayTre(homNay) * PHI_MOT_NGAY; }

    @Override public String toString() {
        return "PhieuMuon[" + ma + ", " + maSach + ", " + maDocGia + ", han=" + hanTra + "]";
    }
}
