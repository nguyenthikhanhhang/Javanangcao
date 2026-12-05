package vn.dau.thuvien.core;

import java.text.Normalizer;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import vn.dau.thuvien.model.Sach;
import vn.dau.thuvien.model.TheLoai;

/** Search criteria; null fields are ignored. Text match is accent-insensitive. */
public record TieuChi(String tieuDe, String tacGia, TheLoai theLoai, Integer tuNam, Integer denNam) {
    private static final Pattern DAU = Pattern.compile("\\p{M}+");

    public static String boDau(String s) {
        String d = DAU.matcher(Normalizer.normalize(s, Normalizer.Form.NFD)).replaceAll("");
        return d.replace('đ', 'd').replace('Đ', 'D').toLowerCase();
    }

    public Predicate<Sach> viTu() {
        Predicate<Sach> p = s -> true;
        if (tieuDe != null) { String k = boDau(tieuDe); p = p.and(s -> boDau(s.tieuDe()).contains(k)); }
        if (tacGia != null) { String k = boDau(tacGia); p = p.and(s -> boDau(s.tacGia()).contains(k)); }
        if (theLoai != null) p = p.and(s -> s.theLoai() == theLoai);
        if (tuNam != null) p = p.and(s -> s.namXb() >= tuNam);
        if (denNam != null) p = p.and(s -> s.namXb() <= denNam);
        return p;
    }

    /** Parses "tieude=java;tacgia=an;theloai=CNTT;tu=2015;den=2022". */
    public static TieuChi phanTich(String chuoi) throws ThuVienException {
        String td = null, tg = null;
        TheLoai tl = null;
        Integer tu = null, den = null;
        try {
            for (String cap : chuoi.split(";")) {
                if (cap.isBlank()) continue;
                String[] kv = cap.split("=", 2);
                if (kv.length < 2) throw new ThuVienException(ThuVienException.Ma.LENH_SAI, "thiếu '=' trong: " + cap);
                String v = kv[1].trim();
                switch (kv[0].trim().toLowerCase()) {
                    case "tieude" -> td = v;
                    case "tacgia" -> tg = v;
                    case "theloai" -> tl = TheLoai.tu(v);
                    case "tu" -> tu = Integer.valueOf(v);
                    case "den" -> den = Integer.valueOf(v);
                    default -> throw new ThuVienException(ThuVienException.Ma.LENH_SAI, "tiêu chí lạ: " + kv[0]);
                }
            }
        } catch (IllegalArgumentException e) { // NumberFormatException is a subclass
            throw new ThuVienException(ThuVienException.Ma.LENH_SAI, e.getMessage());
        }
        return new TieuChi(td, tg, tl, tu, den);
    }
}
