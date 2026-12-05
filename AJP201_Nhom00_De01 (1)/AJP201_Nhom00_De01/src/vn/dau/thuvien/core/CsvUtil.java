package vn.dau.thuvien.core;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/** Minimal CSV helper: quotes fields containing commas or quotes. */
final class CsvUtil {
    private CsvUtil() { }

    static String dong(String... truong) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < truong.length; i++) {
            if (i > 0) sb.append(',');
            String f = truong[i] == null ? "" : truong[i];
            if (f.contains(",") || f.contains("\"")) f = '"' + f.replace("\"", "\"\"") + '"';
            sb.append(f);
        }
        return sb.toString();
    }

    static List<String> tach(String dong) {
        List<String> kq = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean trongNhay = false;
        for (int i = 0; i < dong.length(); i++) {
            char c = dong.charAt(i);
            if (trongNhay) {
                if (c == '"' && i + 1 < dong.length() && dong.charAt(i + 1) == '"') { cur.append('"'); i++; }
                else if (c == '"') trongNhay = false;
                else cur.append(c);
            } else if (c == '"') trongNhay = true;
            else if (c == ',') { kq.add(cur.toString()); cur.setLength(0); }
            else cur.append(c);
        }
        kq.add(cur.toString());
        return kq;
    }

    /** Reads data rows, skipping the header line. */
    static List<List<String>> doc(Path tep) throws IOException {
        List<List<String>> kq = new ArrayList<>();
        if (!Files.exists(tep)) return kq;
        try (BufferedReader r = Files.newBufferedReader(tep, StandardCharsets.UTF_8)) {
            String d = r.readLine(); // header
            while ((d = r.readLine()) != null) if (!d.isBlank()) kq.add(tach(d));
        }
        return kq;
    }

    /** Writes to a temp file then moves it, so a crash never leaves half a file. */
    static void ghi(Path tep, String tieuDe, List<String> cacDong) throws IOException {
        Path tam = tep.resolveSibling(tep.getFileName() + ".tmp");
        try (BufferedWriter w = Files.newBufferedWriter(tam, StandardCharsets.UTF_8)) {
            w.write(tieuDe);
            w.newLine();
            for (String d : cacDong) { w.write(d); w.newLine(); }
        }
        Files.move(tam, tep, StandardCopyOption.REPLACE_EXISTING);
    }
}
