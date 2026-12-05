package vn.dau.thuvien.kiemthu;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import vn.dau.thuvien.core.NhatKy;
import vn.dau.thuvien.core.ThuVien;
import vn.dau.thuvien.core.ThuVienException;
import vn.dau.thuvien.core.TieuChi;
import vn.dau.thuvien.mang.MayChu;
import vn.dau.thuvien.mang.MayKhach;
import vn.dau.thuvien.model.DocGia;
import vn.dau.thuvien.model.PhieuMuon;
import vn.dau.thuvien.model.Sach;
import vn.dau.thuvien.model.TheLoai;

/** Dependency-free test runner: java -cp out vn.dau.thuvien.kiemthu.KiemThu */
public class KiemThu {
    private static int dat, hong;

    static void kiem(boolean dieuKien, String ten) {
        if (dieuKien) { dat++; System.out.println("  [PASS] " + ten); }
        else { hong++; System.out.println("  [FAIL] " + ten); }
    }

    static ThuVien mau() throws ThuVienException { return mau(new NhatKy(null, 100)); }

    static ThuVien mau(NhatKy nk) throws ThuVienException {
        ThuVien tv = new ThuVien(nk);
        tv.them(new Sach("A", "Lập trình Java", "An", TheLoai.CNTT, 2020, 2));
        tv.them(new Sach("B", "Cấu trúc dữ liệu", "Bình", TheLoai.CNTT, 2018, 1));
        tv.them(new Sach("C", "Kinh tế vi mô", "Cường", TheLoai.KINH_TE, 2015, 3));
        for (int i = 1; i <= 5; i++) tv.themDocGia(new DocGia("D" + i, "Độc giả " + i));
        return tv;
    }

    static boolean loi(ThuVienException.Ma ma, Runnable2 viec) {
        try { viec.chay(); return false; } catch (ThuVienException e) { return e.ma() == ma; }
    }

    @FunctionalInterface interface Runnable2 { void chay() throws ThuVienException; }

    public static void main(String[] args) throws Exception {
        System.out.println("1. Tìm kiếm không phân biệt dấu");
        ThuVien tv = mau();
        kiem(tv.tim(TieuChi.phanTich("tieude=cau truc")).size() == 1, "gõ không dấu vẫn tìm ra 'Cấu trúc dữ liệu'");
        kiem(tv.tim(TieuChi.phanTich("theloai=CNTT;tu=2019")).size() == 1, "lọc thể loại và năm từ 2019");
        kiem(tv.tim(TieuChi.phanTich("")).size() == 3, "tiêu chí rỗng trả đủ 3 sách");
        kiem(loi(ThuVienException.Ma.LENH_SAI, () -> TieuChi.phanTich("nam=abc")), "tiêu chí lạ bị từ chối");

        System.out.println("2. Mượn, trả, phí trễ");
        PhieuMuon p = tv.muon("D1", "A");
        kiem(tv.soConLai("A") == 1, "mượn xong còn 1 bản");
        kiem(loi(ThuVienException.Ma.DANG_MUON, () -> tv.muon("D1", "A")), "cùng độc giả mượn lại cuốn đang giữ bị từ chối");
        tv.muon("D2", "B");
        kiem(loi(ThuVienException.Ma.HET_SACH, () -> tv.muon("D3", "B")), "sách hết bản bị từ chối");
        kiem(loi(ThuVienException.Ma.KHONG_CO_SACH, () -> tv.muon("D3", "Z")), "mã sách lạ bị từ chối");
        kiem(loi(ThuVienException.Ma.KHONG_CO_PHIEU, () -> tv.tra("D3", "A")), "trả sách chưa mượn bị từ chối");
        tv.tua(20); // 20 days later: 6 days overdue
        PhieuMuon tra = tv.tra("D1", "A");
        kiem(tra.phiTre(tv.homNay()) == 6L * PhieuMuon.PHI_MOT_NGAY, "trễ 6 ngày thì phí 12.000 đồng");
        kiem(tv.soConLai("A") == 2, "trả xong đủ 2 bản");

        System.out.println("3. Thống kê bằng Streams");
        ThuVien t2 = mau();
        t2.muon("D1", "A"); t2.tra("D1", "A");
        t2.muon("D2", "A"); t2.tra("D2", "A");
        t2.muon("D3", "A"); t2.tra("D3", "A");
        t2.muon("D1", "B"); t2.tra("D1", "B");
        t2.muon("D4", "C");
        var top = t2.topMuon(2);
        kiem(top.size() == 2 && top.get(0).maSach().equals("A") && top.get(0).luotMuon() == 3, "TOP: A mượn 3 lượt đứng đầu");
        kiem(top.get(1).luotMuon() == 1, "TOP: hạng hai 1 lượt");
        t2.tua(20);
        t2.muon("D5", "B");
        var qh = t2.docGiaQuaHan();
        kiem(qh.size() == 1 && qh.get(0).maDocGia().equals("D4") && qh.get(0).tongPhi() == 12_000, "QUAHAN: chỉ D4, phí 12.000");

        System.out.println("4. Lưu và nạp CSV (có dấu phẩy trong tiêu đề)");
        Path tam = Files.createTempDirectory("tv-test");
        ThuVien t3 = mau();
        t3.them(new Sach("E", "Java, Streams và hàm", "Khoa \"K\"", TheLoai.CNTT, 2024, 2));
        t3.muon("D1", "E");
        t3.luu(tam);
        ThuVien t4 = ThuVien.nap(tam, new NhatKy(null, 10));
        kiem(t4.timSach("E").map(Sach::tieuDe).orElse("").equals("Java, Streams và hàm"), "tiêu đề có dấu phẩy giữ nguyên");
        kiem(t4.timSach("E").map(Sach::tacGia).orElse("").equals("Khoa \"K\""), "dấu nháy kép giữ nguyên");
        kiem(t4.soConLai("E") == 1 && t4.phieuDangMuon("D1").size() == 1, "phiếu đang mượn khôi phục, tồn tính lại");
        kiem(loi(ThuVienException.Ma.DANG_MUON, () -> t4.muon("D1", "E")), "sau nạp vẫn chặn mượn trùng");

        System.out.println("5. Tranh chấp: 64 luồng cùng mượn một cuốn còn 1 bản");
        int sai = 0;
        ExecutorService bo = Executors.newFixedThreadPool(64);
        for (int vong = 0; vong < 200; vong++) {
            ThuVien t5 = new ThuVien(new NhatKy(null, 10));
            t5.them(new Sach("X", "Sách hot", "T", TheLoai.KHAC, 2020, 1));
            for (int i = 0; i < 64; i++) t5.themDocGia(new DocGia("D" + i, "Người " + i));
            CyclicBarrier rao = new CyclicBarrier(64);
            AtomicInteger ok = new AtomicInteger();
            List<Future<?>> fs = new java.util.ArrayList<>();
            for (int i = 0; i < 64; i++) {
                String dg = "D" + i;
                fs.add(bo.submit(() -> {
                    try { rao.await(); t5.muon(dg, "X"); ok.incrementAndGet(); }
                    catch (ThuVienException e) { /* expected for the 63 losers */ }
                    catch (Exception e) { throw new RuntimeException(e); }
                }));
            }
            for (Future<?> f : fs) f.get();
            if (ok.get() != 1 || t5.soPhieuDangMuon("X") != 1 || t5.soConLai("X") != 0) sai++;
        }
        bo.shutdown();
        kiem(sai == 0, "200 vòng, mỗi vòng đúng 1 người mượn được (số vòng sai: " + sai + ")");

        System.out.println("6. Máy chủ TCP thật");
        NhatKy nk = new NhatKy(null, 200);
        ThuVien t6 = mau(nk); // library and server must share one log
        try (MayChu may = new MayChu(t6, nk, 0, 16, 100, null)) {
            int cong = may.khoiDong();
            try (Socket s = new Socket("localhost", cong);
                 BufferedReader vao = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                 PrintWriter ra = new PrintWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8))) {
                var r1 = MayKhach.goi(vao, ra, "TIM tieude=java");
                kiem(r1.get(0).equals("OK 1") && r1.get(1).startsWith("A|Lập trình Java"), "TIM trả đúng một dòng");
                var r2 = MayKhach.goi(vao, ra, "MUON D1 A");
                kiem(r2.get(0).equals("OK 1") && r2.get(1).contains("đang mượn"), "MUON thành công");
                var r3 = MayKhach.goi(vao, ra, "MUON D1 A");
                kiem(r3.get(0).startsWith("ERR DANG_MUON"), "MUON trùng trả ERR DANG_MUON");
                var r4 = MayKhach.goi(vao, ra, "BAYBA");
                kiem(r4.get(0).startsWith("ERR LENH_SAI"), "lệnh lạ trả ERR LENH_SAI và kết nối vẫn sống");
                var r5 = MayKhach.goi(vao, ra, "PHIEU D1");
                kiem(r5.get(0).equals("OK 1"), "PHIEU liệt kê phiếu đang mượn, kết nối còn dùng được");

                System.out.println("7. Luồng nền quét quá hạn (chu kỳ 100 ms)");
                MayKhach.goi(vao, ra, "TUA 20");
                Thread.sleep(500);
                long lan1 = nk.dem("CANHBAO");
                Thread.sleep(400);
                long lan2 = nk.dem("CANHBAO");
                kiem(lan1 == 1 && lan2 == 1, "một phiếu quá hạn chỉ cảnh báo đúng 1 lần dù quét nhiều lượt");
                var r6 = MayKhach.goi(vao, ra, "QUAHAN");
                kiem(r6.get(0).equals("OK 1") && r6.get(1).startsWith("D1|"), "QUAHAN liệt kê D1");
                MayKhach.goi(vao, ra, "QUIT");
            }
        }

        System.out.println();
        System.out.println("KẾT QUẢ: " + dat + " đạt, " + hong + " hỏng");
        if (hong > 0) System.exit(1);
    }
}
