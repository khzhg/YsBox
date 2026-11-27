package com.fongmi.android.tv.utils;

import android.util.Log;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 音乐页/详情页/悬浮球交接链路专用日志。
 * 同时输出到 logcat（tag=HANDOFF）并追加写入 /storage/emulated/0/Download/Operit/handoff.log。
 */
public final class HandoffLog {

    private static final String TAG = "HANDOFF";
    private static final String DIR = "/storage/emulated/0/Download/Operit";
    private static final String FILE = DIR + "/handoff.log";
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
            try (FileWriter w = new FileWriter(new File(FILE), true)) {
                w.append(line).append('\n');
            }
        } catch (Throwable ignored) {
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
