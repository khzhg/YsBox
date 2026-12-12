package com.fongmi.android.tv.player.extractor;

import android.net.Uri;

import com.fongmi.android.tv.Constant;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.exception.ExtractException;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.UrlUtil;
import com.github.catvod.runtime.ThunderRuntime;
import com.github.catvod.utils.Crypto;
import com.github.catvod.utils.Path;
import com.github.catvod.utils.RuntimeModule;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.regex.Pattern;

/**
 * 官方 RuntimeModule 版迅雷解析器。
 * <p>
 * 通过 RuntimeModule.THUNDER 在同进程用 DexClassLoader 加载官方
 * runtime-thunder 插件（com.fongmi.runtime.thunder），不再使用自研 Binder 插件。
 * 磁力/种子解析遵循官方策略：parse 后轮询任务状态（2=完成）再读取种子信息。
 */
public class Thunder implements Source.Extractor {

    private static final List<String> SCHEMES = List.of("magnet", "thunder", "ed2k");
    private static volatile ThunderRuntime runtime;

    private static ThunderRuntime runtime() throws ExtractException {
        synchronized (Thunder.class) {
            // 每次获取都清除加载失败缓存，避免上一次异常导致后续永久失败（原来必须重启）
            RuntimeModule.THUNDER.resetEntryFailure();
            if (runtime == null) {
                // 识别到迅雷/磁力链接：若插件未安装，自动下载安装并提示用户
                if (!ThunderPluginAutoInstaller.isInstalled(com.fongmi.android.tv.App.get())) {
                    ThunderPluginAutoInstaller.ensureInstalled();
                    throw new ExtractException("正在自动下载安装迅雷插件，请在系统界面确认安装后重新播放");
                }
                RuntimeModule.refresh();
                runtime = RuntimeModule.THUNDER.entry(ThunderRuntime.class);
            }
            return runtime;
        }
    }
    private static void releaseRuntime() {
        // 不再调用 r.release()：迅雷 native so 载入进程后无法卸载，release() 会 unInit SDK，
        // 导致下次 entry() 复用已失效实例/初始化失败，表现为"只有第一次能播放，重启才好"。
        // 这里只清宿主侧静态引用，保留 RuntimeModule 缓存的实例与已初始化的 SDK。
        runtime = null;
        RuntimeModule.THUNDER.resetEntryFailure();
    }
    /** 状态校验：3=失败抛错，其余返回状态码。 */
    private static int taskStatus(ThunderRuntime.Status status) throws ExtractException {
        if (status == null) throw new ExtractException("Task status unavailable");
        if (status.taskStatus() == 3) throw new ExtractException(status.errorMessage());
        return status.taskStatus();
    }

    /** 轮询直到任务完成（状态 2）或超时。 */
    private static <T> T awaitTask(Callable<T> poll) throws Exception {
        long start = System.nanoTime();
        long timeout = java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(Constant.TIMEOUT_VOD);
        while (System.nanoTime() - start < timeout) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            T value = poll.call();
            if (value != null) return value;
            Thread.sleep(100);
        }
        throw new ExtractException(ResUtil.getString(R.string.error_play_timeout));
    }

    @Override
    public boolean match(Uri uri) {
        return SCHEMES.contains(UrlUtil.scheme(uri)) || Parser.isTorrent(uri.toString());
    }

    @Override
    public String fetch(String url) throws Exception {
        ThunderRuntime rt = runtime();
        Uri uri = UrlUtil.uri(url);
        // 本地种子播放 URI: magnet:///.../xxx.torrent?name=yyy.mp4&index=0
        // 这种 URL 官方 SDK 的 addThunderTask 不支持，需走 addTorrentTask + bt 子任务轮询。
        Selection selection = getSelection(uri);
        if (selection != null) return fetchTorrent(rt, selection);
        // 普通 thunder/ed2k 下载链接
        File savePath = Path.thunder(Crypto.md5(url));
        // 同一链接第二次进入：文件已下载好则直接复用本地文件，跳过创建任务，
        // 避免 SDK 对相同 url/savePath 重复建任务导致状态冲突而无法播放。
        File cached = findDownloaded(savePath);
        if (cached != null) return rt.getLocalUrl(cached);
        ThunderRuntime.Task task = rt.addThunderTask(url, savePath);
        File file = awaitTask(() -> taskStatus(rt.getTaskInfo(task)) == 2 ? task.getSaveFile() : null);
        return rt.getLocalUrl(file);
    }
    /** 在下载目录中寻找已下载完成的媒体文件（排除种子），供同链接二次播放直接复用。 */
    private static File findDownloaded(File dir) {
        if (dir == null || !dir.isDirectory()) return null;
        File[] files = dir.listFiles();
        if (files == null) return null;
        for (File f : files) {
            if (f.isFile() && f.length() > 0 && !f.getName().toLowerCase(Locale.ROOT).endsWith(".torrent")) return f;
        }
        return null;
    }

    /** 解析本地种子播放 URI，非此类 URI 返回 null。 */
    private static Selection getSelection(Uri uri) throws Exception {
        String scheme = UrlUtil.scheme(uri);
        if (!"magnet".equals(scheme)) return null;
        String path = uri.getPath();
        String name = uri.getQueryParameter("name");
        String indexStr = uri.getQueryParameter("index");
        if (path == null || path.isEmpty() || name == null || name.isEmpty() || indexStr == null) return null;
        int index;
        try {
            index = Integer.parseInt(indexStr);
        } catch (NumberFormatException e) {
            return null;
        }
        if (index < 0 || !path.toLowerCase(Locale.ROOT).endsWith(".torrent")) return null;
        File torrent = new File(path).getCanonicalFile();
        File parent = torrent.getParentFile();
        if (parent == null) return null;
        File media = new File(parent, name).getCanonicalFile();
        return new Selection(torrent, media, index);
    }

    /** 添加种子任务并等待指定文件下载完成，返回本地播放地址。 */
    private static String fetchTorrent(ThunderRuntime rt, Selection selection) throws Exception {
        File torrent = selection.torrent();
        File parent = torrent.getParentFile();
        // 同一链接第二次进入：目标媒体文件已存在则直接复用，跳过创建任务，避免冲突。
        File cachedMedia = selection.media();
        if (cachedMedia != null && cachedMedia.isFile() && cachedMedia.length() > 0) return rt.getLocalUrl(cachedMedia);
        ThunderRuntime.Task task = rt.addTorrentTask(torrent, parent, selection.index());
        // bt 子任务：状态 0 表示进行中，非 0 表示完成（3 为失败）；保留任务到 exit() 统一清理，
        // 不在此处 stopTask，避免中断/删除刚下载好的文件。
        File media = awaitTask(() -> {
            ThunderRuntime.Status status = rt.getBtSubTaskInfo(task, selection.index());
            if (status == null) return null;
            return taskStatus(status) == 0 ? null : selection.media();
        });
        return rt.getLocalUrl(media);
    }

    private record Selection(File torrent, File media, int index) {
    }

    @Override
    public void stop() {
        // 任务在 exit() 里统一 release
    }

    @Override
    public void exit() {
        releaseRuntime();
    }

    /** 磁力 / 种子解析为剧集列表，供 Source.parse 使用。 */
    public static class Parser implements Callable<List<Episode>> {

        private static final Pattern PATTERN = Pattern.compile("^(magnet|thunder|ed2k):.*", Pattern.CASE_INSENSITIVE);
        private final String url;

        private Parser(String url) {
            this.url = url;
        }

        public static boolean match(String url) {
            if (url == null) return false;
            return PATTERN.matcher(url).find() || isTorrent(url);
        }

        public static Parser get(String url) {
            return new Parser(url);
        }

        static boolean isTorrent(String url) {
            if (url == null) return false;
            if ("magnet".equals(UrlUtil.scheme(url))) return false;
            String path = UrlUtil.path(url.split(";", 2)[0]);
            return path != null && path.toLowerCase(Locale.ROOT).endsWith(".torrent");
        }

        @Override
        public List<Episode> call() throws Exception {
            RuntimeModule.THUNDER.resetEntryFailure();
            if (!ThunderPluginAutoInstaller.isInstalled(com.fongmi.android.tv.App.get())) {
                ThunderPluginAutoInstaller.ensureInstalled();
                throw new ExtractException("正在自动下载安装迅雷插件，请在系统界面确认安装后重新播放");
            }
            ThunderRuntime rt = RuntimeModule.THUNDER.entry(ThunderRuntime.class);
            File savePath = Path.thunder(Crypto.md5(url));
            // 同一链接二次解析：已有 .torrent 则直接读取，跳过建任务，避免重复任务冲突。
            File cachedTorrent = findTorrent(savePath);
            if (cachedTorrent != null) {
                List<Episode> cached = new ArrayList<>();
                for (ThunderRuntime.Media info : rt.getTorrentInfo(cachedTorrent)) {
                    cached.add(Episode.create(info.fileName(), info.size(), info.playUrl()));
                }
                if (!cached.isEmpty()) return cached;
            }
            ThunderRuntime.Task task = rt.parse(url, savePath);
            try {
                // 磁力/thunder 需等待元数据任务完成（状态 2）拿到 .torrent；
                // 本地 .torrent 则 task.getSaveFile() 已可直接读取。
                File torrent = awaitTask(() -> taskStatus(rt.getTaskInfo(task)) == 2 ? task.getSaveFile() : null);
                List<Episode> episodes = new ArrayList<>();
                for (ThunderRuntime.Media info : rt.getTorrentInfo(torrent)) {
                    episodes.add(Episode.create(info.fileName(), info.size(), info.playUrl()));
                }
                if (episodes.isEmpty()) throw new ExtractException("no episodes");
                return episodes;
            } finally {
                try {
                    rt.stopTask(task);
                } catch (Throwable ignored) {
                }
            }
        }
        private static File findTorrent(File dir) {
            if (dir == null || !dir.isDirectory()) return null;
            File[] files = dir.listFiles();
            if (files == null) return null;
            for (File f : files) {
                if (f.isFile() && f.length() > 0 && f.getName().toLowerCase(Locale.ROOT).endsWith(".torrent")) return f;
            }
            return null;
        }
    }
}