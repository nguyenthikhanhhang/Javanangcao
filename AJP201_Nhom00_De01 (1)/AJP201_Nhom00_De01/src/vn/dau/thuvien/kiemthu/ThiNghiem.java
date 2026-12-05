package vn.dau.thuvien.kiemthu;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import vn.dau.thuvien.core.NhatKy;
import vn.dau.thuvien.core.ThuVien;
import vn.dau.thuvien.core.ThuVienException;
import vn.dau.thuvien.mang.MayChu;
import vn.dau.thuvien.mang.MayKhach;
import vn.dau.thuvien.model.DocGia;
import vn.dau.thuvien.model.Sach;
import vn.dau.thuvien.model.TheLoai;

/** Experiments for the report: java -cp out vn.dau.thuvien.kiemthu.ThiNghiem */
public class ThiNghiem {
    public static void main(String[] args) throws Exception {
        System.out.println("Máy đo: " + Runtime.getRuntime().availableProcessors() + " luồng phần cứng, "
                + System.getProperty("java.vm.name") + " " + System.getProperty("java.version"));
        System.out.println();
        thiNghiem1();
        thiNghiem2();
        thiNghiem3();
    }

    // ---------------------------------------------------------------- TN1
    /** In-process: with and without the per-book lock. */
    static void thiNghiem1() throws Exception {
        final int luong = 64, vong = 2000;
        System.out.println("TN1: " + luong + " luồng cùng mượn một cuốn, " + vong + " vòng mỗi cấu hình");
        System.out.println("Cau hinh\tsoBan\tvong_vuot_ban\ttong_ban_vuot\tthoi_gian_ms");
        ExecutorService bo = Executors.newFixedThreadPool(luong);
        for (boolean dongBo : new boolean[]{false, true}) {
            for (int soBan : new int[]{1, 5}) {
                int vongSai = 0;
                long vuot = 0;
                long t0 = System.nanoTime();
                for (int v = 0; v < vong; v++) {
                    ThuVien tv = new ThuVien(dongBo, new NhatKy(null, 10));
                    tv.them(new Sach("X", "Sách hot", "T", TheLoai.KHAC, 2020, soBan));
                    for (int i = 0; i < luong; i++) tv.themDocGia(new DocGia("D" + i, "Người " + i));
                    CyclicBarrier rao = new CyclicBarrier(luong);
                    AtomicInteger ok = new AtomicInteger();
                    List<Future<?>> fs = new ArrayList<>();
                    for (int i = 0; i < luong; i++) {
                        String dg = "D" + i;
                        fs.add(bo.submit(() -> {
                            try { rao.await(); tv.muon(dg, "X"); ok.incrementAndGet(); }
                            catch (ThuVienException e) { /* lost the race, fine */ }
                            catch (Exception e) { throw new RuntimeException(e); }
                        }));
                    }
                    for (Future<?> f : fs) f.get();
                    if (ok.get() > soBan) { vongSai++; vuot += ok.get() - soBan; }
                }
                long ms = (System.nanoTime() - t0) / 1_000_000;
                System.out.println((dongBo ? "co khoa" : "khong khoa") + "\t" + soBan + "\t"
                        + vongSai + "/" + vong + "\t" + vuot + "\t" + ms);
            }
        }
        bo.shutdown();
        System.out.println();
    }

    // ---------------------------------------------------------------- TN2
    /** Over real TCP: 50 clients, one single-copy book per round. */
    static void thiNghiem2() throws Exception {
        final int khach = 50, vong = 300;
        System.out.println("TN2: " + khach + " máy khách TCP cùng gửi MUON một cuốn 1 bản, " + vong + " vòng");
        NhatKy nk = new NhatKy(null, 100);
        ThuVien tv = new ThuVien(nk);
        for (int i = 0; i < khach; i++) tv.themDocGia(new DocGia("K" + i, "Khách " + i));
        int[] thanhCong = new int[vong];
        int[] hetSach = new int[vong];
        try (MayChu may = new MayChu(tv, nk, 0, 64, 60_000, null)) {
            int cong = may.khoiDong();
            CyclicBarrier a = new CyclicBarrier(khach), b = new CyclicBarrier(khach);
            AtomicInteger lamLoi = new AtomicInteger();
            List<Thread> ds = new ArrayList<>();
            for (int i = 0; i < khach; i++) {
                final int id = i;
                Thread t = new Thread(() -> {
                    try (Socket s = new Socket("localhost", cong);
                         BufferedReader vao = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                         PrintWriter ra = new PrintWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8))) {
                        for (int v = 0; v < vong; v++) {
                            a.await();
                            if (id == 0) MayKhach.goi(vao, ra, "THEM B" + v + "|Sách vòng " + v + "|T|KHAC|2020|1");
                            b.await();
                            String r = MayKhach.goi(vao, ra, "MUON K" + id + " B" + v).get(0);
                            synchronized (thanhCong) {
                                if (r.startsWith("OK")) thanhCong[v]++;
                                else if (r.contains("HET_SACH")) hetSach[v]++;
                                else lamLoi.incrementAndGet();
                            }
                        }
                    } catch (Exception e) {
                        lamLoi.incrementAndGet();
                        e.printStackTrace();
                    }
                });
                ds.add(t);
                t.start();
            }
            for (Thread t : ds) t.join();
            int dung = 0;
            for (int v = 0; v < vong; v++) if (thanhCong[v] == 1 && hetSach[v] == khach - 1) dung++;
            System.out.println("Số vòng có đúng 1 OK và " + (khach - 1) + " ERR HET_SACH: " + dung + "/" + vong);
            System.out.println("Phản hồi bất thường: " + lamLoi.get());
            System.out.println("Tổng phiếu đã tạo: " + tv.topMuon(1000).stream().mapToLong(ThuVien.ThongKeSach::luotMuon).sum());
        }
        System.out.println();
    }

    // ---------------------------------------------------------------- TN3
    /** Throughput and latency versus number of concurrent clients. */
    static void thiNghiem3() throws Exception {
        final long msMoiMuc = 3000;
        String[] tuKhoa = {"java", "toan", "kinh", "co so", "mang", "ly thuyet", "thong ke", "marketing"};
        System.out.println("TN3: thông lượng theo số máy khách, mỗi mức chạy " + msMoiMuc + " ms");
        System.out.println("Hon hop: 60% TIM, 20% cap MUON+TRA, 10% TOP 5, 10% PHIEU");
        System.out.println("khach\tyeu_cau\treq_moi_giay\ttb_ms\tp95_ms");
        for (int khach : new int[]{1, 2, 4, 8, 16, 32, 64}) {
            NhatKy nk = new NhatKy(null, 100);
            ThuVien tv = new ThuVien(nk);
            TheLoai[] tl = TheLoai.values();
            String[] ten = {"Lập trình Java", "Toán rời rạc", "Kinh tế vi mô", "Cơ sở dữ liệu", "Mạng máy tính",
                    "Lý thuyết đồ thị", "Xác suất thống kê", "Marketing căn bản"};
            for (int i = 0; i < 40; i++)
                tv.them(new Sach("S" + i, ten[i % ten.length] + " " + i, "Tác giả " + i, tl[i % tl.length], 2000 + i, 1_000_000));
            for (int i = 0; i < khach; i++) tv.themDocGia(new DocGia("K" + i, "Khách " + i));
            AtomicLong yeuCau = new AtomicLong();
            long[] tong = new long[1];
            int[] lichSu = new int[20000]; // 10-microsecond buckets
            try (MayChu may = new MayChu(tv, nk, 0, 128, 60_000, null)) {
                int cong = may.khoiDong();
                long hetGio = System.nanoTime() + msMoiMuc * 1_000_000;
                List<Thread> ds = new ArrayList<>();
                for (int i = 0; i < khach; i++) {
                    final int id = i;
                    Thread t = new Thread(() -> {
                        Random rd = new Random(id);
                        long dem = 0, sum = 0;
                        int[] cuc = new int[lichSu.length];
                        try (Socket s = new Socket("localhost", cong);
                             BufferedReader vao = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                             PrintWriter ra = new PrintWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8))) {
                            while (System.nanoTime() < hetGio) {
                                int x = rd.nextInt(100);
                                String sach = "S" + rd.nextInt(40);
                                String[] lenh = x < 60 ? new String[]{"TIM tieude=" + tuKhoa[rd.nextInt(tuKhoa.length)]}
                                        : x < 80 ? new String[]{"MUON K" + id + " " + sach, "TRA K" + id + " " + sach}
                                        : x < 90 ? new String[]{"TOP 5"}
                                        : new String[]{"PHIEU K" + id};
                                for (String l : lenh) {
                                    long t0 = System.nanoTime();
                                    MayKhach.goi(vao, ra, l);
                                    long dt = System.nanoTime() - t0;
                                    cuc[(int) Math.min(cuc.length - 1, dt / 10_000)]++;
                                    sum += dt;
                                    dem++;
                                }
                            }
                        } catch (Exception e) {
                            e.printStackTrace();
                        }
                        synchronized (tong) {
                            tong[0] += sum;
                            for (int k = 0; k < cuc.length; k++) lichSu[k] += cuc[k];
                        }
                        yeuCau.addAndGet(dem);
                    });
                    ds.add(t);
                    t.start();
                }
                for (Thread t : ds) t.join();
            }
            long n = yeuCau.get();
            long nguong = (long) Math.ceil(n * 0.95), luyKe = 0;
            int p95 = 0;
            for (int k = 0; k < lichSu.length; k++) { luyKe += lichSu[k]; if (luyKe >= nguong) { p95 = k; break; } }
            System.out.printf("%d\t%d\t%.0f\t%.3f\t%.2f%n", khach, n, n * 1000.0 / msMoiMuc,
                    tong[0] / 1e6 / n, (p95 + 1) * 0.01);
        }
        System.out.println();
    }
}
