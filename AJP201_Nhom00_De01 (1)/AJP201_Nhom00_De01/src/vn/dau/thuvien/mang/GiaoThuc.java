package vn.dau.thuvien.mang;

import static vn.dau.thuvien.core.ThuVienException.Ma.LENH_SAI;

import java.util.ArrayList;
import java.util.List;
import vn.dau.thuvien.core.NhatKy;
import vn.dau.thuvien.core.ThuVien;
import vn.dau.thuvien.core.ThuVienException;
import vn.dau.thuvien.core.TieuChi;
import vn.dau.thuvien.model.DocGia;
import vn.dau.thuvien.model.PhieuMuon;
import vn.dau.thuvien.model.Sach;
import vn.dau.thuvien.model.TheLoai;

/** Text protocol: parses one request line and returns the response data lines. */
public final class GiaoThuc {
    public static final String TRO_GIUP = """
            TIM [tieude=..;tacgia=..;theloai=..;tu=..;den=..]   tim sach
            MUON <maDG> <maSach>          muon sach
            TRA <maDG> <maSach>           tra sach, in phi tre
            PHIEU <maDG>                  phieu dang muon cua doc gia
            DATTRUOC <maDG> <maSach>      xep hang cho sach da het
            TOP <n>                       n sach muon nhieu nhat
            QUAHAN                        doc gia dang qua han
            THEM ma|tieude|tacgia|theloai|nam|soban    them sach
            THEMDG ma|ten                 them doc gia
            TUA <n>                       tua dong ho thu vien n ngay (demo)
            NGAY                          ngay hien tai cua thu vien
            NHATKY <n>                    n dong nhat ky cuoi
            QUIT                          ngat ket noi""";

    private final ThuVien tv;
    private final NhatKy nhatKy;

    public GiaoThuc(ThuVien tv, NhatKy nhatKy) {
        this.tv = tv;
        this.nhatKy = nhatKy;
    }

    public List<String> xuLy(String dong) throws ThuVienException {
        String[] t = dong.trim().split("\\s+", 2);
        String doi = t.length > 1 ? t[1] : "";
        return switch (t[0].toUpperCase()) {
            case "TIM" -> tv.tim(TieuChi.phanTich(doi)).stream().map(this::dongSach).toList();
            case "MUON" -> {
                String[] a = thamSo(doi, 2);
                yield List.of(dongPhieu(tv.muon(a[0], a[1])));
            }
            case "TRA" -> {
                String[] a = thamSo(doi, 2);
                yield List.of(dongPhieu(tv.tra(a[0], a[1])));
            }
            case "PHIEU" -> {
                String[] a = thamSo(doi, 1);
                yield tv.phieuDangMuon(a[0]).stream().map(this::dongPhieu).toList();
            }
            case "DATTRUOC" -> {
                String[] a = thamSo(doi, 2);
                yield List.of("vi tri " + tv.datTruoc(a[0], a[1]));
            }
            case "TOP" -> {
                int n = soNguyen(thamSo(doi, 1)[0]);
                yield tv.topMuon(n).stream()
                        .map(k -> k.maSach() + "|" + k.tieuDe() + "|" + k.luotMuon()).toList();
            }
            case "QUAHAN" -> tv.docGiaQuaHan().stream()
                    .map(q -> q.maDocGia() + "|" + q.ten() + "|" + q.soSach() + "|" + q.tongPhi()).toList();
            case "THEM" -> {
                String[] f = doi.split("\\|", -1);
                if (f.length != 6) throw new ThuVienException(LENH_SAI, "THEM cần 6 trường, cách nhau bởi |");
                try {
                    tv.them(new Sach(f[0].trim(), f[1].trim(), f[2].trim(), TheLoai.tu(f[3]),
                            soNguyen(f[4].trim()), soNguyen(f[5].trim())));
                } catch (IllegalArgumentException e) {
                    throw new ThuVienException(LENH_SAI, e.getMessage());
                }
                yield List.of("da them " + f[0].trim());
            }
            case "THEMDG" -> {
                String[] f = doi.split("\\|", -1);
                if (f.length != 2) throw new ThuVienException(LENH_SAI, "THEMDG cần 2 trường: ma|ten");
                try {
                    tv.themDocGia(new DocGia(f[0].trim(), f[1].trim()));
                } catch (IllegalArgumentException e) {
                    throw new ThuVienException(LENH_SAI, e.getMessage());
                }
                yield List.of("da them " + f[0].trim());
            }
            case "TUA" -> {
                tv.tua(soNguyen(thamSo(doi, 1)[0]));
                yield List.of(tv.homNay().toString());
            }
            case "NGAY" -> List.of(tv.homNay().toString());
            case "NHATKY" -> new ArrayList<>(nhatKy.ganNhat(soNguyen(thamSo(doi, 1)[0])));
            case "HELP" -> TRO_GIUP.lines().toList();
            default -> throw new ThuVienException(LENH_SAI, "lệnh không có: " + t[0]);
        };
    }

    private static String[] thamSo(String doi, int soLuong) throws ThuVienException {
        String[] a = doi.isBlank() ? new String[0] : doi.trim().split("\\s+");
        if (a.length != soLuong) throw new ThuVienException(LENH_SAI, "cần đúng " + soLuong + " tham số");
        return a;
    }

    private static int soNguyen(String s) throws ThuVienException {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            throw new ThuVienException(LENH_SAI, "không phải số nguyên: " + s);
        }
    }

    private String dongSach(Sach s) {
        return s.ma() + "|" + s.tieuDe() + "|" + s.tacGia() + "|" + s.theLoai().name() + "|" + s.namXb()
                + "|" + tv.soConLai(s.ma()) + "/" + s.soBan();
    }

    private String dongPhieu(PhieuMuon p) {
        var hn = tv.homNay();
        return p.ma() + "|" + p.maSach() + "|" + p.maDocGia() + "|" + p.ngayMuon() + "|" + p.hanTra()
                + "|" + p.trangThai(hn).nhan() + "|phi " + p.phiTre(hn);
    }
}
