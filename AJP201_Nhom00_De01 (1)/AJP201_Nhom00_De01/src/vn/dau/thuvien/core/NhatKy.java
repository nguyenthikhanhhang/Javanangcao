package vn.dau.thuvien.core;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Thread-safe log: a bounded in-memory tail plus an optional append-only file. */
public class NhatKy {
    private static final DateTimeFormatter DANG = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final Deque<String> gan = new ArrayDeque<>(); // guarded by this
    private final int toiDa;
    private final Path tep; // may be null (memory only)

    public NhatKy(Path tep, int toiDa) {
        this.tep = tep;
        this.toiDa = toiDa;
    }

    public synchronized void ghi(String muc, String noiDung) {
        String dong = LocalDateTime.now().format(DANG) + " [" + muc + "] " + noiDung;
        gan.addLast(dong);
        if (gan.size() > toiDa) gan.removeFirst();
        if (tep != null) {
            try (BufferedWriter w = Files.newBufferedWriter(tep,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
                w.write(dong);
                w.newLine();
            } catch (IOException e) {
                System.err.println("không ghi được nhật ký: " + e.getMessage());
            }
        }
    }

    public synchronized List<String> ganNhat(int n) {
        List<String> tatCa = new ArrayList<>(gan);
        return tatCa.subList(Math.max(0, tatCa.size() - n), tatCa.size());
    }

    public synchronized long dem(String muc) {
        return gan.stream().filter(d -> d.contains("[" + muc + "]")).count();
    }
}
