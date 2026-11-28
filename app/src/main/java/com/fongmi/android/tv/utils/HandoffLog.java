package com.fongmi.android.tv.utils;
import android.util.Log;
import java.io.File;
import java.io.FileWriter;
import java.io.RandomAccessFile;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
/**
 * 音乐页/详情页/悬浮球交接链路专用日志。
 * 同时输出到 logcat（tag=HANDOFF）并追加写入 /storage/emulated/0/Download/Operit/handoff.log。
 * 带大小上限：超过 MAX_BYTES 时保留最近一半，避免长期占用存储 / IO 变慢。
 */
public final class HandoffLog {
    private static final String TAG = "HANDOFF";
    private static final String DIR = "/storage/emulated/0/Download/Operit";
    private static final String FILE = DIR + "/handoff.log";
    private static final long MAX_BYTES = 512L * 1024L;   // 512KB 上限
    private static final SimpleDateFormat FMT = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US);
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private HandoffLog() {
    }
    public static void log(String msg, Object... args) {
        String text;
        try {
            text = (args == null || args.length == 0) ? msg : String.format(msg, args);
        } catch (Throwable t) {
            text = msg;
        }
        try {
            Log.d(TAG, text);
        } catch (Throwable ignored) {
        }
        final String line = FMT.format(new Date()) + " [" + Thread.currentThread().getName() + "] " + text;
        IO.execute(() -> append(line));
    }
    private static void append(String line) {
        try {
            File dir = new File(DIR);
            if (!dir.exists()) dir.mkdirs();
            File f = new File(FILE);
            // 超限裁剪：保留最近 MAX_BYTES/2 的内容，从行首开始（避免截出半行乱码）
            if (f.exists() && f.length() > MAX_BYTES) trimKeepTail(f, MAX_BYTES / 2);
            try (FileWriter w = new FileWriter(f, true)) {
                w.append(line).append('\n');
            }
        } catch (Throwable ignored) {
        }
    }
    /** 保留文件尾部 keepBytes 字节，且从完整的一行开始 */
    private static void trimKeepTail(File f, long keepBytes) {
        RandomAccessFile raf = null;
        try {
            raf = new RandomAccessFile(f, "rw");
            long len = raf.length();
            if (len <= keepBytes) return;
            long start = len - keepBytes;
            raf.seek(start);
            byte[] buf = new byte[4096];
            int n = raf.read(buf);
            // 跳过第一行不完整部分：找到第一个 '\n'
            if (n > 0) {
                for (int i = 0; i < n; i++) {
                    if (buf[i] == '\n') { start += i + 1; break; }
                }
            }
            byte[] tail = new byte[(int) (len - start)];
            raf.seek(start);
            raf.readFully(tail);
            raf.setLength(0);
            raf.write(tail);
        } catch (Throwable ignored) {
        } finally {
            if (raf != null) try { raf.close(); } catch (Throwable ignored) { }
        }
    }
    public static void clear() {
        IO.execute(() -> {
            try {
                File f = new File(FILE);
                if (f.exists()) f.delete();
            } catch (Throwable ignored) {
            }
        });
    }
}