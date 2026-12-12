package com.fongmi.android.tv.player.extractor.thunder;

import android.os.SystemClock;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.exception.ExtractException;
import com.fongmi.android.tv.utils.Download;
import com.fongmi.android.tv.utils.ResUtil;
import com.github.catvod.utils.Path;
import com.github.catvod.utils.Util;
import com.xunlei.downloadlib.XLTaskHelper;
import com.xunlei.downloadlib.parameter.GetTaskId;
import com.xunlei.downloadlib.parameter.TorrentFileInfo;
import com.xunlei.downloadlib.parameter.XLTaskInfo;

import java.io.File;
import java.util.Arrays;
import java.util.List;

/**
 * 内置迅雷引擎实现。
 * <p>
 * 依赖 {@code app/libs/thunder-release.aar}（含 libxl_stat.so / libxl_thunder_sdk.so）。
 * 逻辑与改造前的 {@code com.fongmi.android.tv.player.extractor.Thunder} 完全等价，
 * 仅把 {@code com.xunlei.*} 引用收敛到本文件，宿主其余代码不再接触迅雷 SDK。
 * <p>
 * P3 阶段删除 aar 后，本类将不再被编译（由 ThunderEngines 条件反射加载）。
 */
public class LocalThunderEngine implements ThunderEngine {

    private GetTaskId taskId;
    private volatile Boolean available;
    private String reason;

    @Override
    public boolean isAvailable() {
        if (available != null) return available;
        try {
            // 触发 so 加载 + 引擎初始化，失败则说明本包未携带 native
            XLTaskHelper.get();
            available = true;
        } catch (Throwable e) {
            reason = e instanceof UnsatisfiedLinkError ? "内置迅雷 native 未打包" : String.valueOf(e.getMessage());
            available = false;
        }
        return available;
    }

    @Override
    public String unavailableReason() {
        isAvailable();
        return available ? null : reason;
    }

    @Override
    public String resolveSingle(String url, File savePath) {
        taskId = XLTaskHelper.get().addThunderTask(url, savePath);
        return XLTaskHelper.get().getLocalUrl(taskId.getSaveFile());
    }

    @Override
    public String playTorrent(File torrent, File parent, String name, int index) throws Exception {
        taskId = XLTaskHelper.get().addTorrentTask(torrent, parent, index);
        for (int i = 0; i < 100; i++) {
            XLTaskInfo info = XLTaskHelper.get().getBtSubTaskInfo(taskId, index).mTaskInfo;
            if (info.mTaskStatus == 3) throw new ExtractException(info.getErrorMsg());
            if (info.mTaskStatus != 0) return XLTaskHelper.get().getLocalUrl(new File(parent, name));
            SystemClock.sleep(100);
        }
        throw new ExtractException(ResUtil.getString(R.string.error_play_timeout));
    }

    @Override
    public List<Episode> parseEpisodes(String url, File savePath) {
        boolean torrent = isTorrent(url);
        GetTaskId id = XLTaskHelper.get().parse(url, savePath);
        if (!torrent && !id.getRealUrl().startsWith("magnet")) return Arrays.asList(toEpisode(id));
        if (torrent && url.startsWith("http")) Download.create(url, id.getSaveFile()).get();
        if (!torrent) waitDone(id);
        try {
            return XLTaskHelper.get().getTorrentInfo(id.getSaveFile()).getMedias().stream().map(this::toEpisode).toList();
        } finally {
            XLTaskHelper.get().stopTask(id);
        }
    }

    private void waitDone(GetTaskId id) {
        for (int i = 0; i < 100; i++) {
            if (XLTaskHelper.get().getTaskInfo(id).getTaskStatus() == 2) return;
            SystemClock.sleep(100);
        }
    }

    private Episode toEpisode(GetTaskId id) {
        return Episode.create(id.getFileName(), id.getRealUrl());
    }

    private Episode toEpisode(TorrentFileInfo info) {
        return Episode.create(info.getFileName(), info.getSize(), info.getPlayUrl());
    }

    /** 与改造前 Thunder.Parser.isTorrent 同口径。 */
    static boolean isTorrent(String url) {
        return !url.startsWith("magnet") && url.split(";")[0].toLowerCase().endsWith(".torrent");
    }

    /** 计算该 url 对应的下载目录，与改造前 Path.thunder(Util.md5(url)) 同口径。 */
    static File savePathOf(String url) {
        return Path.thunder(Util.md5(url));
    }

    @Override
    public void stop() {
        if (taskId == null) return;
        XLTaskHelper.get().deleteTask(taskId);
        XLTaskHelper.get().release();
        taskId = null;
    }

    @Override
    public void release() {
        XLTaskHelper.get().release();
        taskId = null;
    }
}
