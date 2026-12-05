package vn.dau.thuvien;

import java.nio.file.Files;
import java.nio.file.Path;
import vn.dau.thuvien.core.NhatKy;
import vn.dau.thuvien.core.ThuVien;
import vn.dau.thuvien.mang.MayChu;

/** Entry point: java -jar thuvien.jar [cong] [thuMucDuLieu] [chuKyQuetGiay]. */
public class Main {
    public static void main(String[] args) throws Exception {
        int cong = args.length > 0 ? Integer.parseInt(args[0]) : 5000;
        Path thuMuc = Path.of(args.length > 1 ? args[1] : "data");
        long chuKyGiay = args.length > 2 ? Long.parseLong(args[2]) : 60;

        Files.createDirectories(thuMuc);
        NhatKy nhatKy = new NhatKy(thuMuc.resolve("nhatky.log"), 500);
        ThuVien tv = Files.exists(thuMuc.resolve("sach.csv"))
                ? ThuVien.nap(thuMuc, nhatKy)
                : new ThuVien(nhatKy);

        MayChu may = new MayChu(tv, nhatKy, cong, 100, chuKyGiay * 1000, thuMuc);
        Runtime.getRuntime().addShutdownHook(new Thread(may::close, "dong-may-chu"));
        int c = may.khoiDong();
        System.out.println("Máy chủ thư viện chạy ở cổng " + c + ", " + tv.soSach()
                + " đầu sách, quét quá hạn mỗi " + chuKyGiay + " giây. Ctrl+C để dừng.");
        Thread.currentThread().join();
    }
}
