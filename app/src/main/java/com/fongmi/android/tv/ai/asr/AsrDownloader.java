package com.fongmi.android.tv.ai.asr;

import android.text.TextUtils;

import com.fongmi.android.tv.utils.Download;

import java.io.File;

/**
 * ASR 模型/插件共用的文件下载器：抽取两个 Manager 中完全重复的
 * attemptDownload（异步转同步等待 + 超时）+ 异常摘要逻辑。
 * 主备源切换、SHA 校验、临时文件策略由调用方各自处理（两者策略不同）。
 */
final class AsrDownloader {
    private AsrDownloader() {}

    /** 单次下载尝试：把 Download 回调转成同步等待，失败/超时抛异常 */
    static void attemptDownload(String url, File dest, long timeoutMs,
                                DownloadListener listener) throws Exception {
        final Exception[] error = new Exception[1];
        final boolean[] done = new boolean[1];
        if (dest.exists()) dest.delete();
        Download.create(url, dest).start(new Download.Callback() {
            @Override public void progress(int progress) {
                if (listener != null) listener.onProgress(progress);
            }
            @Override public void success(File file) {
                synchronized (done) { done[0] = true; done.notifyAll(); }
            }
            @Override public void error(String msg) {
                synchronized (done) {
                    error[0] = new Exception(TextUtils.isEmpty(msg) ? "下载失败" : msg);
                    done.notifyAll();
                }
            }
        });
        synchronized (done) {
            long deadline = System.currentTimeMillis() + timeoutMs;
            while (!done[0] && error[0] == null) {
                long wait = deadline - System.currentTimeMillis();
                if (wait <= 0) break;
                done.wait(wait);
            }
        }
        if (error[0] != null) throw error[0];
        if (!done[0]) throw new Exception("下载超时");
    }

    /** 异常信息摘要（避免超长堆栈污染提示文案） */
    static String shortMsg(Exception e) {
        String m = e == null || e.getMessage() == null ? "未知错误" : e.getMessage();
        return m.length() > 60 ? m.substring(0, 60) + "…" : m;
    }

    interface DownloadListener {
        void onProgress(int progress);
    }
}