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
 * 软件运行日志：分类/详情/搜索/播放/交接/错误。
 * 同时输出到 logcat（tag=RUNTIME）并追加写入 /storage/emulated/0/YsBoxTV/runtime.log。
 * 带大小上限：超过 MAX_BYTES 时保留最近一半，避免长期占用存储 / IO 变慢。
 */
public final class HandoffLog {
    private static final String TAG = "RUNTIME";
    private static final String DIR = "/storage/emulated/0/YsBoxTV";
    private static final String FILE = DIR + "/runtime.log";
    private static final long MAX_BYTES = 512L * 1024L;   // 512KB 上限
    // SimpleDateFormat 非线程安全；日志可能来自多线程，用 ThreadLocal 避免并发错乱/异常
    private static final ThreadLocal<SimpleDateFormat> FMT = new ThreadLocal<SimpleDateFormat>() {
        @Override protected SimpleDateFormat initialValue() {
            return new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US);
        }
    };
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private HandoffLog() {
    }
    /** 警告日志 */
    public static void warn(String msg, Object... args) { log("[W] " + msg, args); }
    /** 错误日志 */
    public static void error(String msg, Object... args) { log("[E] " + msg, args); }
    /** 强制日志：忽略设置开关，用于一次性诊断，始终落盘。 */
    public static void force(String msg, Object... args) { write(msg, args); }
    public static void log(String msg, Object... args) {
        // 总开关：关闭时不写文件也不打 logcat
        try { if (!com.fongmi.android.tv.setting.Setting.isHandoffLog()) return; } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        write(msg, args);
    }
    private static void write(String msg, Object... args) {
        // 每隔一天（24h）自动清理一次
        checkAutoClean();
        String text;
        try {
            text = (args == null || args.length == 0) ? msg : String.format(msg, args);
        } catch (Throwable t) {
            text = msg;
        }
        try {
            Log.d(TAG, text);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        final String line = FMT.get().format(new Date()) + " [" + Thread.currentThread().getName() + "] " + text;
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
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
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
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); } finally {
            if (raf != null) try { raf.close(); } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
    }
    /** 每隔一天自动清理：距上次清理 >= 24 小时则清空并重置时间戳。 */
    private static final String KEY_LAST_CLEAN = "handoff_log_last_clean";
    private static volatile long lastCleanCheck = -1L;
    private static void checkAutoClean() {
        // 日志高频调用：用内存标记节流，24h 内不再重复入队 IO 任务（否则单线程 IO 队列被无意义任务塞满）
        long now = System.currentTimeMillis();
        if (lastCleanCheck >= 0L && now - lastCleanCheck < 24L * 60L * 60L * 1000L) return;
        lastCleanCheck = now;
        IO.execute(() -> {
            try {
                long last = com.github.catvod.utils.Prefers.getLong(KEY_LAST_CLEAN, 0L);
                long t = System.currentTimeMillis();
                if (last == 0L) { com.github.catvod.utils.Prefers.put(KEY_LAST_CLEAN, t); return; }
                if (t - last >= 24L * 60L * 60L * 1000L) {
                    File f = new File(FILE);
                    if (f.exists()) f.delete();
                    com.github.catvod.utils.Prefers.put(KEY_LAST_CLEAN, t);
                }
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        });
    }
    /** 获取日志文件（供查看/分享入口使用）。 */
    public static java.io.File getLogFile() { return new java.io.File(FILE); }
    public static void clear() {
        IO.execute(() -> {
            try {
                File f = new File(FILE);
                if (f.exists()) f.delete();
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        });
    }
}