package vn.dau.thuvien.mang;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** Console client: sends each typed line and prints the response block. */
public class MayKhach {
    /** Sends one request and returns the response lines, status line first. */
    public static java.util.List<String> goi(BufferedReader vao, PrintWriter ra, String lenh) throws IOException {
        ra.print(lenh + "\n");
        ra.flush();
        String dau = vao.readLine();
        if (dau == null) throw new IOException("máy chủ đã đóng kết nối");
        java.util.List<String> kq = new java.util.ArrayList<>();
        kq.add(dau);
        if (dau.startsWith("OK ")) {
            int n = Integer.parseInt(dau.substring(3).trim());
            for (int i = 0; i < n; i++) kq.add(vao.readLine());
        }
        return kq;
    }

    public static void main(String[] args) throws IOException {
        String host = args.length > 0 ? args[0] : "localhost";
        int cong = args.length > 1 ? Integer.parseInt(args[1]) : 5000;
        try (Socket s = new Socket(host, cong);
             BufferedReader vao = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter ra = new PrintWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
             BufferedReader ban = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            System.out.println("Đã kết nối " + host + ":" + cong + ". Gõ HELP để xem lệnh, QUIT để thoát.");
            String dong;
            while ((dong = ban.readLine()) != null) {
                if (dong.isBlank()) continue;
                goi(vao, ra, dong).forEach(System.out::println);
                if (dong.trim().equalsIgnoreCase("QUIT")) break;
            }
        }
    }
}
