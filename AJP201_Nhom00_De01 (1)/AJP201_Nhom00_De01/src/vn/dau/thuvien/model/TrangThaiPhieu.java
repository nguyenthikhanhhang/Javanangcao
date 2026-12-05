package vn.dau.thuvien.model;

/** State of a loan slip, derived from dates (never stored). */
public enum TrangThaiPhieu {
    DANG_MUON("đang mượn"), QUA_HAN("quá hạn"), DA_TRA("đã trả");

    private final String nhan;

    TrangThaiPhieu(String nhan) { this.nhan = nhan; }

    public String nhan() { return nhan; }
}
