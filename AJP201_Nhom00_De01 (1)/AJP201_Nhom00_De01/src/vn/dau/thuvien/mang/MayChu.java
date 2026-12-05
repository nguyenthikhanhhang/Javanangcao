package vn.dau.thuvien.mang;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import vn.dau.thuvien.core.NhatKy;
import vn.dau.thuvien.core.ThuVien;
import vn.dau.thuvien.core.ThuVienException;

/**
 * Multi-threaded TCP server: one accept thread, a fixed pool of handler threads
 * (one connection per handler), and a scheduler thread that scans overdue slips.
 *
 * Response format: "OK n" followed by n data lines, or a single "ERR CODE message".
 */
public class MayChu implements AutoCloseable {
    private final ThuVien tv;
    private final NhatKy nhatKy;
    private final GiaoThuc giaoThuc;
    private final int cong;
    private final long chuKyQuetMs;
    private final Path thuMucDuLieu; // null = never persist
    private final ExecutorService bo;
    private final ScheduledExecutorService nen = Executors.newScheduledThreadPool(1, r -> {
        Thread t = new Thread(r, "nen-quet");
        t.setDaemon(true);
        return t;
    });
    private ServerSocket ss;
    private volatile boolean dangChay;

    public MayChu(ThuVien tv, NhatKy nhatKy, int cong, int soLuongLuong,
                  long chuKyQuetMs, Path thuMucDuLieu) {
        this.tv = tv;
        this.nhatKy = nhatKy;
        this.giaoThuc = new GiaoThuc(tv, nhatKy);
        this.cong = cong;
        this.chuKyQuetMs = chuKyQuetMs;
        this.thuMucDuLieu = thuMucDuLieu;
        this.bo = Executors.newFixedThreadPool(soLuongLuong);
    }

    /** Starts listening; returns the real port (useful when cong = 0). */
    public int khoiDong() throws IOException {
        ss = new ServerSocket(cong);
        dangChay = true;
        nen.scheduleAtFixedRate(this::quetAnToan, chuKyQuetMs, chuKyQuetMs, TimeUnit.MILLISECONDS);
        if (thuMucDuLieu != null)
            nen.scheduleAtFixedRate(this::luuAnToan, 30_000, 30_000, TimeUnit.MILLISECONDS);
        Thread nhan = new Thread(this::vongNhan, "nhan-khach");
        nhan.setDaemon(true);
        nhan.start();
        nhatKy.ghi("MAYCHU", "lắng nghe cổng " + ss.getLocalPort());
        return ss.getLocalPort();
    }

    private void vongNhan() {
        while (dangChay) {
            try {
                Socket s = ss.accept();
                bo.execute(() -> phucVu(s));
            } catch (IOException e) {
                if (dangChay) nhatKy.ghi("LOI", "accept: " + e.getMessage());
            }
        }
    }

    // A task that throws would silently cancel all later runs, so catch everything here.
    private void quetAnToan() {
        try {
            tv.quetQuaHan();
        } catch (RuntimeException e) {
            nhatKy.ghi("LOI", "quét quá hạn: " + e);
        }
    }

    private void luuAnToan() {
        try {
            tv.luu(thuMucDuLieu);
        } catch (IOException | RuntimeException e) {
            nhatKy.ghi("LOI", "lưu dữ liệu: " + e);
        }
    }

    private void phucVu(Socket s) {
        try (s;
             BufferedReader vao = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter ra = new PrintWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8))) {
            String dong;
            while ((dong = vao.readLine()) != null) {
                if (dong.isBlank()) continue;
                if (dong.trim().equalsIgnoreCase("QUIT")) {
                    gui(ra, "OK 0\n");
                    break;
                }
                gui(ra, traLoi(dong));
            }
        } catch (IOException e) {
            // client vanished; the try-with-resources has already closed the socket
        }
    }

    private String traLoi(String dong) {
        try {
            List<String> kq = giaoThuc.xuLy(dong);
            StringBuilder sb = new StringBuilder("OK ").append(kq.size()).append('\n');
            kq.forEach(d -> sb.append(d).append('\n'));
            return sb.toString();
        } catch (ThuVienException e) {
            return "ERR " + e.ma() + " " + e.getMessage() + "\n";
        } catch (RuntimeException e) {
            nhatKy.ghi("LOI", dong + " -> " + e);
            return "ERR LOI_NOI_BO " + e.getClass().getSimpleName() + "\n";
        }
    }

    private static void gui(PrintWriter ra, String noiDung) {
        ra.print(noiDung);
        ra.flush();
    }

    @Override public void close() {
        dangChay = false;
        try {
            if (ss != null) ss.close();
        } catch (IOException ignored) { }
        nen.shutdownNow();
        bo.shutdownNow();
        try {
            bo.awaitTermination(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (thuMucDuLieu != null) luuAnToan();
    }
}
