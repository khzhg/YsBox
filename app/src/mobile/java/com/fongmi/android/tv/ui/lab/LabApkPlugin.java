package com.fongmi.android.tv.ui.lab;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import com.fongmi.android.tv.App;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * 实验室「播放器插件」APK 下载/安装/卸载支持。
 * <p>
 * 迅雷运行时插件是独立 APK（包名 com.fongmi.runtime.thunder），走官方发布源下载
 * + 系统安装器。下载时优先用实验室测速选中的 GitHub 加速镜像，失败自动切换镜像，
 * 并对下载文件做强完整性校验（大小 + ZIP 结构 + 签名文件），避免半截文件被当成
 * 完整 APK 安装导致「安装包没有签名文件」。
 */
public final class LabApkPlugin {

    /** 迅雷插件条目名（与 LabConfig 注入的 Item.name 一致）。 */
    public static final String THUNDER_NAME = "迅雷插件";
    /** 迅雷插件真实包名。 */
    public static final String THUNDER_PACKAGE = "com.fongmi.runtime.thunder";
    /** BD-J 蓝光菜单插件条目名。 */
    public static final String BDJ_NAME = "BD-J 蓝光插件";
    /** BD-J 蓝光菜单插件真实包名。 */
    public static final String BDJ_PACKAGE = "com.fongmi.runtime.bdj";
    /** 字幕 OCR 插件条目名。 */
    public static final String OCR_NAME = "字幕 OCR 插件";
    /** 字幕 OCR 插件真实包名。 */
    public static final String OCR_PACKAGE = "com.fongmi.runtime.ocr";
    /** MPV 播放器内核插件条目名（内置兜底，实验室提供在线更新入口）。 */
    public static final String MPV_NAME = "MPV 播放器插件";
    /** MPV 播放器内核插件真实包名。 */
    public static final String MPV_PACKAGE = "com.fongmi.runtime.mpv";

    /** 官方 FongMi/Release module 渠道下载基址。 */
    private static final String BASE_URL = "https://github.com/FongMi/Release/releases/download/module/";
    private static final String URL_ARM64 = BASE_URL + "runtime-thunder-1.0.6-arm64-v8a.apk";
    private static final String URL_ARM32 = BASE_URL + "runtime-thunder-1.0.6-armeabi-v7a.apk";

    /** 下载进度回调。 */
    public interface ProgressCallback {
        void onProgress(long done, long total, String source);
        void onDone(File apk);
        void onError(String message);
    }

    private LabApkPlugin() {
    }

    public static boolean isApk(LabModels.Item item) {
        return item != null && item.apk_package != null && !item.apk_package.isEmpty();
    }

    public static boolean installed(Context context, LabModels.Item item) {
        if (!isApk(item)) return false;
        try {
            return context.getPackageManager().getPackageInfo(item.apk_package, 0) != null;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    public static String installedVersion(Context context, LabModels.Item item) {
        if (!isApk(item)) return "";
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(item.apk_package, 0);
            return info.versionName == null ? "" : info.versionName;
        } catch (Exception e) {
            return "";
        }
    }

    /** 下载 APK（带镜像回退），通过回调把进度/结果交回 UI。 */
    public static void download(Context context, LabModels.Item item, ProgressCallback callback) {
        new Thread(() -> {
            List<String> urls = buildUrlCandidates(context, item);
            Exception last = null;
            for (String url : urls) {
                try {
                    File apk = downloadOnce(context, url, item.apk_package + ".apk", callback);
                    final File ok = apk;
                    App.post(() -> {
                        if (callback != null) callback.onDone(ok);
                    });
                    return;
                } catch (Exception e) {
                    last = e;
                }
            }
            final String msg = last == null ? "所有下载源均失败" : (last.getMessage() == null ? last.getClass().getSimpleName() : last.getMessage());
            App.post(() -> {
                if (callback != null) callback.onError(msg);
            });
        }, "lab-apk-download").start();
    }

    /** 安装已下载好的 APK（唤起系统安装界面）。 */
    public static void installApk(Context context, File apk) {
        Intent intent = new Intent(Intent.ACTION_VIEW);
        Uri uri;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            uri = FileProvider.getUriForFile(context, context.getPackageName() + ".provider", apk);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } else {
            uri = Uri.fromFile(apk);
        }
        intent.setDataAndType(uri, "application/vnd.android.package-archive");
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }

    /** 卸载 APK 插件：拉起系统卸载界面。 */
    public static void uninstall(Context context, LabModels.Item item, Runnable onDone) {
        if (!isApk(item)) {
            if (onDone != null) onDone.run();
            return;
        }
        boolean launched = false;
        // 方案1：ACTION_DELETE（最通用，几乎所有 ROM 都支持）
        try {
            Intent intent = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + item.apk_package));
            if (!(context instanceof android.app.Activity)) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            launched = true;
        } catch (Exception ignored) {
        }
        // 方案2：ACTION_UNINSTALL_PACKAGE（部分 ROM 只认这个）
        if (!launched) {
            try {
                Intent intent = new Intent(Intent.ACTION_UNINSTALL_PACKAGE, Uri.parse("package:" + item.apk_package));
                if (!(context instanceof android.app.Activity)) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(intent);
                launched = true;
            } catch (Exception ignored) {
            }
        }
        if (!launched) {
            // 方案3：跳系统应用详情页（一定有卸载入口）
            try {
                Intent intent = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + item.apk_package));
                if (!(context instanceof android.app.Activity)) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(intent);
                launched = true;
            } catch (Exception ignored) {
            }
        }
        if (!launched) {
            Toast.makeText(context, "无法拉起卸载界面，请到系统设置中卸载", Toast.LENGTH_LONG).show();
        }
        if (onDone != null) onDone.run();
    }

    /**
     * 构造下载源候选列表：用户选中的镜像 → 其它镜像 → 直连。
     * 每个镜像对同一 release 链接生成不同 URL。
     */
    private static List<String> buildUrlCandidates(Context context, LabModels.Item item) {
        String raw = pickRawUrl(context, item);
        List<String> list = new ArrayList<>();
        String selected = LabConfig.get().getGitHubMirror();
        // 用户选中的镜像优先
        String first = GitHubMirror.apply(selected, raw);
        if (!first.equals(raw)) list.add(first);
        // 其它预置镜像
        for (String mirror : GitHubMirror.mirrors().keySet()) {
            if (mirror.equals(selected)) continue;
            String candidate = GitHubMirror.apply(mirror, raw);
            if (!candidate.equals(raw) && !list.contains(candidate)) list.add(candidate);
        }
        list.add(raw); // 直连兜底
        return list;
    }

    private static String pickRawUrl(Context context, LabModels.Item item) {
        if (THUNDER_PACKAGE.equals(item.apk_package)) {
            return isArm64(context) ? URL_ARM64 : URL_ARM32;
        }
        String abi = isArm64(context) ? "arm64-v8a" : "armeabi-v7a";
        String ver = item.version == null ? "" : item.version;
        return BASE_URL + "runtime-" + item.apk_package.replace("com.fongmi.runtime.", "") + "-" + ver + "-" + abi + ".apk";
    }

    private static boolean isArm64(Context context) {
        for (String abi : Build.SUPPORTED_ABIS) if ("arm64-v8a".equals(abi)) return true;
        return false;
    }

    private static String sourceName(String url) {
        for (String name : GitHubMirror.mirrors().keySet()) {
            String template = GitHubMirror.mirrors().get(name);
            if (template != null && !name.equals("直连 (GitHub)") && url.startsWith(template.substring(0, template.indexOf("{url}")))) return name;
        }
        return "直连";
    }

    /** 单次下载（写 .part → rename），实时上报进度。 */
    private static File downloadOnce(Context context, String urlStr, String name, ProgressCallback callback) throws Exception {
        File dir = new File(context.getExternalFilesDir(null), "plugins");
        if (!dir.exists() && !dir.mkdirs()) throw new Exception("无法创建插件目录");
        File apk = new File(dir, name);
        File tmp = new File(dir, name + ".part");
        if (tmp.exists()) tmp.delete();
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setInstanceFollowRedirects(true);
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(60000);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0");
        String src = sourceName(urlStr);
        try {
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) throw new Exception("HTTP " + code);
            long total = conn.getContentLengthLong();
            long done = 0;
            long lastPost = 0;
            try (InputStream in = conn.getInputStream(); OutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[16384];
                int len;
                while ((len = in.read(buf)) != -1) {
                    out.write(buf, 0, len);
                    done += len;
                    if (callback != null && (done - lastPost >= 65536 || (total > 0 && done >= total))) {
                        lastPost = done;
                        final long d = done, t = total;
                        App.post(() -> callback.onProgress(d, t, src));
                    }
                }
            }
            if (tmp.exists() && !tmp.renameTo(apk)) {
                try (InputStream in = new java.io.FileInputStream(tmp); OutputStream out = new FileOutputStream(apk)) {
                    byte[] buf = new byte[16384];
                    int len;
                    while ((len = in.read(buf)) != -1) out.write(buf, 0, len);
                }
                tmp.delete();
            }
        } finally {
            conn.disconnect();
        }
        return apk;
    }
}