package com.ysbox.thunder;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.os.SystemClock;

import com.xunlei.downloadlib.XLTaskHelper;
import com.xunlei.downloadlib.parameter.GetTaskId;
import com.xunlei.downloadlib.parameter.TorrentFileInfo;
import com.xunlei.downloadlib.parameter.XLTaskInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * 迅雷插件服务：进程内直接持用迅雷 native，通过 AIDL 暴露给主 app。
 * <p>
 * 为何不把 so 打进主 app 后动态加载？
 * 迅雷老库对 nativeLibraryDir / 自身路径 / 签名敏感，
 * 放在独立 APK 里由系统解包到它自己的 nativeLibraryDir 是唯一稳妥方式。
 */
public class ThunderService extends Service {

    public static final int PROTOCOL_VERSION = 1;

    private volatile Boolean ready;
    private volatile String reason;
    private GetTaskId taskId;

    private final IThunderService.Stub binder = new IThunderService.Stub() {

        @Override
        public int getProtocolVersion() {
            return PROTOCOL_VERSION;
        }

        @Override
        public boolean isReady() {
            return ensureReady();
        }

        @Override
        public String getUnavailableReason() {
            ensureReady();
            return Boolean.TRUE.equals(ready) ? "" : (reason == null ? "unknown" : reason);
        }

        @Override
        public String resolveSingle(String url, String savePath) {
            if (!ensureReady()) return "";
            try {
                taskId = XLTaskHelper.get().addThunderTask(url, new File(savePath));
                return XLTaskHelper.get().getLocalUrl(taskId.getSaveFile());
            } catch (Throwable e) {
                return "";
            }
        }

        @Override
        public String parseEpisodes(String url, String savePath) {
            if (!ensureReady()) return "";
            try {
                return toJson(doParse(url, new File(savePath)));
            } catch (Throwable e) {
                return "";
            }
        }

        @Override
        public String playTorrent(String torrentPath, String parentPath, String name, int index) {
            if (!ensureReady()) return "";
            try {
                File torrent = new File(torrentPath);
                File parent = new File(parentPath);
                taskId = XLTaskHelper.get().addTorrentTask(torrent, parent, index);
                for (int i = 0; i < 100; i++) {
                    XLTaskInfo info = XLTaskHelper.get().getBtSubTaskInfo(taskId, index).mTaskInfo;
                    if (info.mTaskStatus == 3) return "";
                    if (info.mTaskStatus != 0) return XLTaskHelper.get().getLocalUrl(new File(parent, name));
                    SystemClock.sleep(100);
                }
                return "";
            } catch (Throwable e) {
                return "";
            }
        }

        @Override
        public void stop() {
            if (taskId == null) return;
            try {
                XLTaskHelper.get().deleteTask(taskId);
                XLTaskHelper.get().release();
            } catch (Throwable ignored) {
            } finally {
                taskId = null;
            }
        }

        @Override
        public void release() {
            try {
                XLTaskHelper.get().release();
            } catch (Throwable ignored) {
            } finally {
                taskId = null;
            }
        }
    };

    private synchronized boolean ensureReady() {
        if (ready != null) return ready;
        try {
            XLTaskHelper.get();
            ready = true;
        } catch (Throwable e) {
            reason = e instanceof UnsatisfiedLinkError ? "native load failed: " + e.getMessage() : String.valueOf(e.getMessage());
            ready = false;
        }
        return ready;
    }

    /** 与内置引擎同口径。 */
    private static boolean isTorrent(String url) {
        return !url.startsWith("magnet") && url.split(";")[0].toLowerCase().endsWith(".torrent");
    }

    private String toJson(List<EpisodeJson> list) throws Exception {
        JSONArray arr = new JSONArray();
        for (EpisodeJson e : list) {
            JSONObject o = new JSONObject();
            o.put("name", e.name == null ? "" : e.name);
            o.put("size", e.size == null ? "" : e.size);
            o.put("url", e.url == null ? "" : e.url);
            arr.put(o);
        }
        return arr.toString();
    }

    private List<EpisodeJson> doParse(String url, File savePath) throws Exception {
        boolean torrent = isTorrent(url);
        GetTaskId id = XLTaskHelper.get().parse(url, savePath);
        List<EpisodeJson> out = new ArrayList<>();
        if (!torrent && !id.getRealUrl().startsWith("magnet")) {
            out.add(new EpisodeJson(id.getFileName(), "", id.getRealUrl()));
            return out;
        }
        if (torrent && url.startsWith("http")) HttpGet.download(url, id.getSaveFile());
        if (!torrent) {
            for (int i = 0; i < 100; i++) {
                if (XLTaskHelper.get().getTaskInfo(id).getTaskStatus() == 2) break;
                SystemClock.sleep(100);
            }
        }
        try {
            for (TorrentFileInfo info : XLTaskHelper.get().getTorrentInfo(id.getSaveFile()).getMedias()) {
                out.add(new EpisodeJson(info.getFileName(), info.getSize(), info.getPlayUrl()));
            }
        } finally {
            XLTaskHelper.get().stopTask(id);
        }
        return out;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }
}
