package vn.dau.thuvien.core;

import static vn.dau.thuvien.core.ThuVienException.Ma.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import vn.dau.thuvien.model.DocGia;
import vn.dau.thuvien.model.PhieuMuon;
import vn.dau.thuvien.model.Sach;
import vn.dau.thuvien.model.TheLoai;
import vn.dau.thuvien.model.TrangThaiPhieu;

/**
 * Shared library state, used concurrently by many client-handler threads.
 *
 * Lock design:
 *  - one monitor per book id (khoaSach) protects "check copies left, then borrow";
 *  - the history list is guarded by its own monitor;
 *  - each slip is guarded by itself (see PhieuMuon);
 *  - lock order is always book -> history list -> slip, so no deadlock.
 * The flag dongBo=false disables the per-book monitor. It exists only to run the
 * negative-control experiment that shows why the lock is needed.
 */
public class ThuVien {
    public static final int SO_NGAY_MUON = 14;

    /** A critical-section body that may throw a domain exception. */
    @FunctionalInterface
    private interface ThaoTac<T> { T chay() throws ThuVienException; }

    public record ThongKeSach(String maSach, String tieuDe, long luotMuon) { }

    public record QuaHan(String maDocGia, String ten, int soSach, long tongPhi) { }

    private final boolean dongBo;
    private final NhatKy nhatKy;

    private final Map<String, Sach> sach = new ConcurrentHashMap<>();
    private final Map<String, DocGia> docGia = new ConcurrentHashMap<>();
    private final Map<String, Integer> conLai = new ConcurrentHashMap<>();
    private final Map<String, Object> khoaSach = new ConcurrentHashMap<>();
    private final Map<String, Deque<String>> hangCho = new ConcurrentHashMap<>(); // guarded by book lock
    private final Map<String, PhieuMuon> dangMuon = new ConcurrentHashMap<>();    // key: docGia|sach
    private final List<PhieuMuon> phieu = new ArrayList<>();                      // all slips, guarded by itself
    private final Set<String> daCanhBao = ConcurrentHashMap.newKeySet();
    private final AtomicInteger demPhieu = new AtomicInteger();
    private final AtomicInteger tuaNgay = new AtomicInteger();
    private final Object khoaTep = new Object();

    public ThuVien(NhatKy nhatKy) { this(true, nhatKy); }

    public ThuVien(boolean dongBo, NhatKy nhatKy) {
        this.dongBo = dongBo;
        this.nhatKy = nhatKy;
    }

    // ------------------------------------------------------------ time
    public LocalDate homNay() { return LocalDate.now().plusDays(tuaNgay.get()); }

    /** Demo helper: moves the library clock forward. */
    public void tua(int soNgay) { tuaNgay.addAndGet(soNgay); }

    // ------------------------------------------------------------ data entry
    public void them(Sach s) throws ThuVienException {
        if (sach.putIfAbsent(s.ma(), s) != null)
            throw new ThuVienException(TRUNG_MA, "đã có sách mã " + s.ma());
        conLai.put(s.ma(), s.soBan());
    }

    public void themDocGia(DocGia d) throws ThuVienException {
        if (docGia.putIfAbsent(d.ma(), d) != null)
            throw new ThuVienException(TRUNG_MA, "đã có độc giả mã " + d.ma());
    }

    // ------------------------------------------------------------ queries
    public Optional<Sach> timSach(String ma) { return Optional.ofNullable(sach.get(ma)); }

    public Optional<DocGia> timDocGia(String ma) { return Optional.ofNullable(docGia.get(ma)); }

    public int soConLai(String maSach) { return conLai.getOrDefault(maSach, 0); }

    public int soSach() { return sach.size(); }

    public List<Sach> tim(TieuChi tc) {
        return sach.values().stream()
                .filter(tc.viTu())
                .sorted(Comparator.comparing(Sach::tieuDe, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Sach::ma))
                .toList();
    }

    public List<PhieuMuon> phieuDangMuon(String maDocGia) {
        return dangMuon.values().stream()
                .filter(p -> p.maDocGia().equals(maDocGia))
                .sorted(Comparator.comparing(PhieuMuon::hanTra).thenComparing(PhieuMuon::ma))
                .toList();
    }

    public int soPhieuDangMuon(String maSach) {
        return (int) dangMuon.values().stream().filter(p -> p.maSach().equals(maSach)).count();
    }

    private List<PhieuMuon> chupLichSu() {
        synchronized (phieu) { return new ArrayList<>(phieu); }
    }

    // ------------------------------------------------------------ borrow / return
    private <T> T trongKhoa(String maSach, ThaoTac<T> viec) throws ThuVienException {
        if (!dongBo) return viec.chay();
        Object khoa = khoaSach.computeIfAbsent(maSach, k -> new Object());
        synchronized (khoa) { return viec.chay(); }
    }

    private void kiemTra(String maDocGia, String maSach) throws ThuVienException {
        if (!docGia.containsKey(maDocGia)) throw new ThuVienException(KHONG_CO_DOC_GIA, "không có độc giả " + maDocGia);
        if (!sach.containsKey(maSach)) throw new ThuVienException(KHONG_CO_SACH, "không có sách " + maSach);
    }

    private static String khoa(String maDocGia, String maSach) { return maDocGia + "|" + maSach; }

    public PhieuMuon muon(String maDocGia, String maSach) throws ThuVienException {
        kiemTra(maDocGia, maSach);
        return trongKhoa(maSach, () -> {
            int con = conLai.get(maSach);
            if (con <= 0) throw new ThuVienException(HET_SACH, "sách " + maSach + " đã hết bản");
            if (dangMuon.containsKey(khoa(maDocGia, maSach)))
                throw new ThuVienException(DANG_MUON, maDocGia + " đang mượn sách " + maSach);
            LocalDate hn = homNay();
            PhieuMuon p = new PhieuMuon("P" + demPhieu.incrementAndGet(), maSach, maDocGia,
                    hn, hn.plusDays(SO_NGAY_MUON), null);
            dangMuon.put(khoa(maDocGia, maSach), p);
            conLai.put(maSach, con - 1);
            synchronized (phieu) { phieu.add(p); }
            nhatKy.ghi("MUON", p.ma() + " " + maDocGia + " mượn " + maSach);
            return p;
        });
    }

    public PhieuMuon tra(String maDocGia, String maSach) throws ThuVienException {
        kiemTra(maDocGia, maSach);
        return trongKhoa(maSach, () -> {
            PhieuMuon p = dangMuon.get(khoa(maDocGia, maSach));
            if (p == null) throw new ThuVienException(KHONG_CO_PHIEU, maDocGia + " không mượn sách " + maSach);
            synchronized (p) { p.datNgayTra(homNay()); }
            dangMuon.remove(khoa(maDocGia, maSach));
            conLai.merge(maSach, 1, Integer::sum);
            nhatKy.ghi("TRA", p.ma() + " " + maDocGia + " trả " + maSach + ", phí " + p.phiTre(homNay()));
            Deque<String> hang = hangCho.get(maSach);
            if (hang != null && !hang.isEmpty()) {
                nhatKy.ghi("THONGBAO", "báo " + hang.pollFirst() + ": sách " + maSach + " đã có lại");
            }
            return p;
        });
    }

    /** Joins the waiting queue of a book that has no copy left; returns the position (1-based). */
    public int datTruoc(String maDocGia, String maSach) throws ThuVienException {
        kiemTra(maDocGia, maSach);
        return trongKhoa(maSach, () -> {
            if (conLai.get(maSach) > 0) throw new ThuVienException(CON_SACH, "sách còn bản, cứ mượn trực tiếp");
            if (dangMuon.containsKey(khoa(maDocGia, maSach)))
                throw new ThuVienException(DANG_MUON, maDocGia + " đang giữ sách này");
            Deque<String> hang = hangCho.computeIfAbsent(maSach, k -> new ArrayDeque<>());
            if (hang.contains(maDocGia)) throw new ThuVienException(TRUNG_MA, maDocGia + " đã đặt trước rồi");
            hang.addLast(maDocGia);
            return hang.size();
        });
    }

    // ------------------------------------------------------------ Streams statistics
    /** Most borrowed books, ties broken by id. */
    public List<ThongKeSach> topMuon(int n) {
        Map<String, Long> dem = chupLichSu().stream()
                .collect(Collectors.groupingBy(PhieuMuon::maSach, Collectors.counting()));
        return dem.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(n)
                .map(e -> new ThongKeSach(e.getKey(), sach.get(e.getKey()).tieuDe(), e.getValue()))
                .toList();
    }

    /** Members with at least one overdue slip, worst first. */
    public List<QuaHan> docGiaQuaHan() {
        LocalDate hn = homNay();
        return dangMuon.values().stream()
                .filter(p -> p.trangThai(hn) == TrangThaiPhieu.QUA_HAN)
                .collect(Collectors.groupingBy(PhieuMuon::maDocGia))
                .entrySet().stream()
                .map(e -> new QuaHan(e.getKey(), docGia.get(e.getKey()).ten(), e.getValue().size(),
                        e.getValue().stream().mapToLong(p -> p.phiTre(hn)).sum()))
                .sorted(Comparator.comparingLong(QuaHan::tongPhi).reversed()
                        .thenComparing(QuaHan::maDocGia))
                .toList();
    }

    public Map<TheLoai, Long> luotMuonTheoTheLoai() {
        return chupLichSu().stream()
                .collect(Collectors.groupingBy(p -> sach.get(p.maSach()).theLoai(),
                        () -> new java.util.EnumMap<>(TheLoai.class), Collectors.counting()));
    }

    /** Background job: logs each newly overdue slip once; returns how many were new. */
    public int quetQuaHan() {
        LocalDate hn = homNay();
        int moi = 0;
        for (PhieuMuon p : dangMuon.values()) {
            if (p.trangThai(hn) == TrangThaiPhieu.QUA_HAN && daCanhBao.add(p.ma())) {
                nhatKy.ghi("CANHBAO", p.ma() + " quá hạn " + p.soNgayTre(hn) + " ngày: "
                        + p.maDocGia() + " chưa trả " + p.maSach());
                moi++;
            }
        }
        return moi;
    }

    // ------------------------------------------------------------ CSV persistence
    public void luu(Path thuMuc) throws IOException {
        synchronized (khoaTep) {
            Files.createDirectories(thuMuc);
            CsvUtil.ghi(thuMuc.resolve("sach.csv"), "ma,tieude,tacgia,theloai,namxb,soban",
                    sach.values().stream().sorted(Comparator.comparing(Sach::ma))
                            .map(s -> CsvUtil.dong(s.ma(), s.tieuDe(), s.tacGia(), s.theLoai().name(),
                                    String.valueOf(s.namXb()), String.valueOf(s.soBan()))).toList());
            CsvUtil.ghi(thuMuc.resolve("docgia.csv"), "ma,ten",
                    docGia.values().stream().sorted(Comparator.comparing(DocGia::ma))
                            .map(d -> CsvUtil.dong(d.ma(), d.ten())).toList());
            CsvUtil.ghi(thuMuc.resolve("phieu.csv"), "ma,masach,madocgia,ngaymuon,hantra,ngaytra",
                    chupLichSu().stream()
                            .map(p -> CsvUtil.dong(p.ma(), p.maSach(), p.maDocGia(), p.ngayMuon().toString(),
                                    p.hanTra().toString(), p.ngayTra() == null ? "" : p.ngayTra().toString()))
                            .toList());
        }
    }

    public static ThuVien nap(Path thuMuc, NhatKy nhatKy) throws IOException, ThuVienException {
        ThuVien tv = new ThuVien(nhatKy);
        for (List<String> r : CsvUtil.doc(thuMuc.resolve("sach.csv")))
            tv.them(new Sach(r.get(0), r.get(1), r.get(2), TheLoai.tu(r.get(3)),
                    Integer.parseInt(r.get(4)), Integer.parseInt(r.get(5))));
        for (List<String> r : CsvUtil.doc(thuMuc.resolve("docgia.csv")))
            tv.themDocGia(new DocGia(r.get(0), r.get(1)));
        int lonNhat = 0;
        for (List<String> r : CsvUtil.doc(thuMuc.resolve("phieu.csv"))) {
            LocalDate tra = r.get(5).isEmpty() ? null : LocalDate.parse(r.get(5));
            PhieuMuon p = new PhieuMuon(r.get(0), r.get(1), r.get(2),
                    LocalDate.parse(r.get(3)), LocalDate.parse(r.get(4)), tra);
            tv.phieu.add(p);
            lonNhat = Math.max(lonNhat, Integer.parseInt(r.get(0).substring(1)));
            if (tra == null) {
                tv.dangMuon.put(khoa(p.maDocGia(), p.maSach()), p);
                tv.conLai.merge(p.maSach(), -1, Integer::sum);
            }
        }
        tv.demPhieu.set(lonNhat);
        return tv;
    }
}
