package vn.dau.thuvien.model;

/** Library member. */
public record DocGia(String ma, String ten) {
    public DocGia {
        if (ma == null || ma.isBlank() || ten == null || ten.isBlank())
            throw new IllegalArgumentException("mã và tên độc giả không được rỗng");
    }
}
