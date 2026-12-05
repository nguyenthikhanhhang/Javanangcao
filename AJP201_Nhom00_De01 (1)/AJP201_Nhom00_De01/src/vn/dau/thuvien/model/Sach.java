package vn.dau.thuvien.model;

import java.util.Objects;

/** Immutable book record; validated in the compact constructor. */
public record Sach(String ma, String tieuDe, String tacGia, TheLoai theLoai, int namXb, int soBan) {
    public Sach {
        Objects.requireNonNull(ma);
        Objects.requireNonNull(tieuDe);
        Objects.requireNonNull(tacGia);
        Objects.requireNonNull(theLoai);
        if (ma.isBlank() || tieuDe.isBlank()) throw new IllegalArgumentException("mã và tiêu đề không được rỗng");
        if (soBan < 1) throw new IllegalArgumentException("số bản phải >= 1");
        if (namXb < 1900 || namXb > 2100) throw new IllegalArgumentException("năm xuất bản không hợp lệ");
    }
}
