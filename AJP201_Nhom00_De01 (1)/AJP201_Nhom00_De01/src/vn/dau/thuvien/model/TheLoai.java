package vn.dau.thuvien.model;

/** Book category; each constant carries its display label. */
public enum TheLoai {
    CNTT("Công nghệ thông tin"),
    TOAN("Toán và khoa học"),
    KINH_TE("Kinh tế"),
    VAN_HOC("Văn học"),
    KHAC("Khác");

    private final String nhan;

    TheLoai(String nhan) { this.nhan = nhan; }

    public String nhan() { return nhan; }

    public static TheLoai tu(String s) {
        try {
            return valueOf(s.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("thể loại không hợp lệ: " + s, e);
        }
    }
}
