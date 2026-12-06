package com.fongmi.android.tv.player.plugin;
import android.content.Context;
import android.os.Build;
import android.text.TextUtils;
import androidx.media3.common.Player;
import com.fongmi.android.tv.App;
import com.fongmi.android.tv.player.engine.PlayerEngine;
import com.fongmi.android.tv.utils.Download;
import com.google.gson.annotations.SerializedName;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import dalvik.system.DexClassLoader;
/**
 * 播放引擎插件管理器。
 *
 * <p>MPV 引擎不再打进 APK（体积原因），改为运行时按需下载 dex + so，
 * 通过 DexClassLoader 加载 {@code com.fongmi.engine.PluginEntry} 并反射创建
 * {@link PlayerEngine}。插件清单 repo.json 与插件包托管在远程，首次使用时下载。</p>
 *
 * <p>插件 dex 内引用的 com.fongmi.android.tv.* 类（PlayerEngine / PlaySpec 等）
 * 由父 ClassLoader 优先加载，因此与宿主共用同一套接口，类型天然兼容。</p>
 */
public final class EnginePlugin {
    /** 插件市场默认索引（取代旧 repo.json；assets/market.json 为随包内置副本） */
    private static final String REPO_URL = "https://raw.githubusercontent.com/hjdhnx/dsplayer-plugin/main/market.json";
    /** 市场包相对路径的拼接基址（索引里 url 多为 packages/xxx.zip 相对路径） */
    private static final String MARKET_BASE_URL = "https://raw.githubusercontent.com/hjdhnx/dsplayer-plugin/main/";
    /** 旧版兜底地址（仅当市场索引里找不到 mpv 条目时使用） */
    private static final String DEFAULT_PLUGIN_URL = MARKET_BASE_URL + "packages/mpv-1.0.5.apk";
    private static final String PLUGIN_ID = "mpv";
    private static final String ENTRY_CLASS = "com.fongmi.engine.PluginEntry";
    private static final String DEX_NAME = "engine.dex";
    private static volatile Class<?> entryClass;
    private static final AtomicBoolean loading = new AtomicBoolean(false);
    /** 下载回调（进度 0-100，非 UI 线程，调用方需切主线程更新界面） */
    public interface Callback {
        void onProgress(int percent);
        void onSuccess();
        void onError(String msg);
    }
    /** repo.json 条目 */
    public static class Item {
        @SerializedName("id") public String id;
        @SerializedName("name") public String name;
        @SerializedName("version") public String version;
        @SerializedName("engine") public String engine;
        @SerializedName("url") public String url;
        @SerializedName("desc") public String desc;
        @SerializedName("sizeText") public String size;
        @SerializedName("builtin") public boolean builtin;
        /** market.json 字段 */
        @SerializedName("type") public String type;
        @SerializedName("platforms") public List<String> platforms;
        @SerializedName("category") public String category;
        @SerializedName("author") public String author;
        @SerializedName("md5") public String md5;
        @SerializedName("sizeBytes") public long sizeBytes;
        @SerializedName("size") public long size2;
        @SerializedName("icon") public String icon;
        @SerializedName("changelog") public String changelog;
    }
    private static class Repo {
        /** 新 market.json 与旧 repo.json 都用 plugins 键 */
        @SerializedName("plugins") public List<Item> plugins;
    }
    private static File root(Context context) {
        return new File(context.getFilesDir(), "engine-plugin");
    }
    private static File pluginDir(Context context) {
        return new File(root(context), PLUGIN_ID);
    }
    private static File dexFile(Context context) {
        return new File(pluginDir(context), DEX_NAME);
    }
    private static String abi() {
        for (String a : Build.SUPPORTED_ABIS) if ("arm64-v8a".equals(a)) return "arm64-v8a";
        return Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "arm64-v8a";
    }
    /** 插件是否已就绪（dex 已下载且类已加载） */
    public static boolean isReady(Context context) {
        return entryClass != null || (dexFile(context).exists() && loadClass(context));
    }
    /** 插件是否已下载到本地 */
    public static boolean isDownloaded(Context context) {
        return dexFile(context).exists();
    }
    /** 当前设备是否支持（插件仅 arm64-v8a） */
    public static boolean isSupported() {
        return "arm64-v8a".equals(abi());
    }
    /**
     * 创建 MPV 引擎（同步）。插件已就绪时返回插件引擎；否则返回 null。
     * 未就绪时后台触发下载，下次进入播放即可用。
     */
    public static PlayerEngine createEngine(Context context, int decode, Player.Listener listener) {
        if (entryClass == null && !loadClass(context)) {
            downloadAsync(context);
            return null;
        }
        try {
            // createEngine(int decode, Player.Listener listener, Context context)
            Object obj = entryClass.getMethod("createEngine", int.class, Player.Listener.class, Context.class)
                    .invoke(entryClass.getDeclaredConstructor().newInstance(), decode, listener, context);
            return obj instanceof PlayerEngine ? (PlayerEngine) obj : null;
        } catch (Throwable e) {
            entryClass = null;
            return null;
        }
    }
    /** 从已下载的 dex 加载 PluginEntry 类 */
    private static boolean loadClass(Context context) {
        File dex = dexFile(context);
        if (!dex.exists()) return false;
        try {
            File opt = new File(pluginDir(context), "opt");
            if (!opt.exists()) opt.mkdirs();
            File lib = new File(pluginDir(context), abi());
            // 按依赖顺序预加载 native 库：mpv 主库/解码库先于 bridge，
            // 保证 dex 内 System.loadLibrary("mpvbridge") 及其依赖都能解析。
            if (lib.exists()) {
                for (String name : new String[]{"libbyteVC2dec.so", "libmpv.so", "libmpvbridge.so"}) {
                    File so = new File(lib, name);
                    if (so.exists()) System.load(so.getAbsolutePath());
                }
            }
            DexClassLoader loader = new DexClassLoader(dex.getAbsolutePath(), opt.getAbsolutePath(),
                    lib.exists() ? lib.getAbsolutePath() : null, EnginePlugin.class.getClassLoader());
            entryClass = loader.loadClass(ENTRY_CLASS);
            return true;
        } catch (Throwable e) {
            entryClass = null;
            return false;
        }
    }
    /** 后台下载插件 zip 并解压 dex + so（播放时静默触发） */
    private static void downloadAsync(Context context) {
        download(context, null, null);
    }
    /** 供设置页调用：下载/重装插件，带进度回调；url 为 null 时从 repo.json 解析。 */
    public static void download(final Context context, final String url, final Callback callback) {
        if (!loading.compareAndSet(false, true)) {
            if (callback != null) callback.onError("正在下载中，请稍候");
            return;
        }
        new Thread(() -> {
            try {
                String target = url != null ? url : resolveUrl(context);
                File zip = new File(root(context), PLUGIN_ID + ".zip");
                downloadFile(target, zip, callback);
                if (callback != null) callback.onProgress(95);
                unzip(zip, pluginDir(context));
                if (!zip.delete()) zip.deleteOnExit();
                loadClass(context);
                if (callback != null) callback.onSuccess();
            } catch (Throwable e) {
                if (callback != null) callback.onError(e.getMessage() == null ? "下载失败" : e.getMessage());
            } finally {
                loading.set(false);
            }
        }, "engine-plugin-download").start();
    }
    /** 插件市场列表：合并 assets/market.json（plugins[]）与 lab.json（lists[]） */
    public static java.util.List<Item> listPlugins(Context context) {
        java.util.List<Item> result = parseItems(readAssets(context, "market.json"));
        if (result.isEmpty()) {
            File repo = new File(root(context), "market.json");
            try {
                if (!repo.exists()) downloadFile(REPO_URL, repo, null);
                result = parseItems(new InputStreamReader(new FileInputStream(repo), StandardCharsets.UTF_8));
            } catch (Throwable ignored) {
            }
        }
        // 兼容 lab.json（实验室环境清单 lists[]）：转成可展示/下载的插件条目
        result.addAll(parseLabList(readAssets(context, "lab.json")));
        return result;
    }
    /** lab.json lists[] → Item：name/group/version/downloads[0].url */
    private static java.util.List<Item> parseLabList(InputStreamReader reader) {
        java.util.List<Item> out = new java.util.ArrayList<>();
        if (reader == null) return out;
        try {
            com.google.gson.JsonObject root = App.gson().fromJson(reader, com.google.gson.JsonObject.class);
            if (root == null || !root.has("lists")) return out;
            com.google.gson.JsonArray arr = root.getAsJsonArray("lists");
            for (com.google.gson.JsonElement el : arr) {
                if (!el.isJsonObject()) continue;
                com.google.gson.JsonObject o = el.getAsJsonObject();
                if (!getBool(o, "available", true) || !getBool(o, "show", true)) continue;
                String name = getStr(o, "name");
                if (name.isEmpty()) continue;
                Item it = new Item();
                it.id = "lab_" + safeId(name);
                it.name = name;
                it.version = getStr(o, "version");
                it.category = getStr(o, "group");
                it.desc = getStr(o, "info");
                it.type = "lab";
                // 取第一条可用下载地址（跳过 localhost 占位）
                com.google.gson.JsonArray dls = o.getAsJsonArray("downloads");
                if (dls != null) for (com.google.gson.JsonElement de : dls) {
                    if (!de.isJsonObject()) continue;
                    String url = getStr(de.getAsJsonObject(), "url");
                    if (!url.isEmpty() && !url.contains("127.0.0.1") && !url.contains("{serverPort}")) {
                        it.url = url;
                        break;
                    }
                }
                out.add(it);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }
    private static String getStr(com.google.gson.JsonObject o, String key) {
        try { return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : ""; }
        catch (Throwable e) { return ""; }
    }
    private static boolean getBool(com.google.gson.JsonObject o, String key, boolean def) {
        try { return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsBoolean() : def; }
        catch (Throwable e) { return def; }
    }
    private static java.util.List<Item> parseItems(InputStreamReader reader) {
        java.util.List<Item> out = new java.util.ArrayList<>();
        if (reader == null) return out;
        try {
            // 用 JsonElement 容错解析：避免某个字段类型不符导致整份索引解析失败
            com.google.gson.JsonObject root = App.gson().fromJson(reader, com.google.gson.JsonObject.class);
            if (root == null || !root.has("plugins")) return out;
            com.google.gson.JsonArray arr = root.getAsJsonArray("plugins");
            for (com.google.gson.JsonElement el : arr) {
                if (!el.isJsonObject()) continue;
                com.google.gson.JsonObject o = el.getAsJsonObject();
                Item it = new Item();
                it.id = getStr(o, "id");
                it.name = getStr(o, "name");
                it.version = getStr(o, "version");
                it.desc = getStr(o, "desc");
                it.url = absoluteUrl(getStr(o, "url"));
                it.type = getStr(o, "type");
                it.category = getStr(o, "category");
                it.author = getStr(o, "author");
                it.icon = getStr(o, "icon");
                try { it.size2 = Long.parseLong(getStr(o, "size").replaceAll("[^0-9]", "")); } catch (Throwable ignored2) { }
                com.google.gson.JsonArray plats = o.getAsJsonArray("platforms");
                if (plats != null) {
                    it.platforms = new java.util.ArrayList<>();
                    for (com.google.gson.JsonElement pe : plats) it.platforms.add(pe.getAsString());
                }
                if (!it.id.isEmpty()) out.add(it);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }
    private static InputStreamReader readAssets(Context context, String name) {
        try {
            return new InputStreamReader(context.getAssets().open(name), StandardCharsets.UTF_8);
        } catch (Throwable e) {
            return null;
        }
    }
    /** 通用市场插件下载：按 id 存到 files/engine-plugin/market/<id>/，回调进度 */
    public static void downloadPlugin(final Context context, final Item item, final Callback callback) {
        if (item == null || TextUtils.isEmpty(item.url)) {
            if (callback != null) callback.onError("这个插件没有下载地址");
            return;
        }
        new Thread(() -> {
            try {
                File dir = new File(new File(root(context), "market"), safeId(item.id));
                if (!dir.exists()) dir.mkdirs();
                String fileName = item.url.substring(item.url.lastIndexOf('/') + 1);
                if (TextUtils.isEmpty(fileName)) fileName = safeId(item.id) + ".zip";
                File pkg = new File(dir, fileName);
                downloadFile(item.url, pkg, callback);
                if (callback != null) callback.onSuccess();
            } catch (Throwable e) {
                if (callback != null) callback.onError(e.getMessage() == null ? "下载失败" : e.getMessage());
            }
        }, "market-plugin-download").start();
    }
    /** 带进度的异步下载：直接用 Download 回调，主线程更新 UI */
    public static void downloadPluginAsync(
            final Context context, final Item item,
            final java.util.function.Consumer<Integer> progress,
            final Runnable success, final java.util.function.Consumer<String> error) {
        if (item == null || TextUtils.isEmpty(item.url)) {
            if (error != null) error.accept("这个插件没有下载地址");
            return;
        }
        File dir = new File(new File(root(context), "market"), safeId(item.id));
        if (!dir.exists()) dir.mkdirs();
        String fileName = item.url.substring(item.url.lastIndexOf('/') + 1);
        if (TextUtils.isEmpty(fileName)) fileName = safeId(item.id) + ".zip";
        final File pkg = new File(dir, fileName);
        Download.create(item.url, pkg).tag(item.url).start(new Download.Callback() {
            @Override public void progress(int p) { App.post(() -> { if (progress != null) progress.accept(p); }); }
            @Override public void success(File file) { App.post(() -> { if (success != null) success.run(); }); }
            @Override public void error(String msg) { App.post(() -> { if (error != null) error.accept(msg); }); }
        });
    }
    /** 判断市场插件是否已下载到本地 */
    public static boolean isMarketPluginDownloaded(Context context, String id) {
        File dir = new File(new File(root(context), "market"), safeId(id));
        return dir.exists() && dir.list() != null && dir.list().length > 0;
    }
    /** 删除已下载的市场插件 */
    public static void deleteMarketPlugin(Context context, String id) {
        deleteRecursive(new File(new File(root(context), "market"), safeId(id)));
    }
    private static String safeId(String id) {
        if (TextUtils.isEmpty(id)) return "unknown";
        return id.replaceAll("[^a-zA-Z0-9_.-]", "_");
    }
    /** 删除插件（释放空间） */
    public static void delete(Context context) {
        entryClass = null;
        deleteRecursive(pluginDir(context));
    }
    /** 插件占用空间（字节） */
    public static long getPluginSize(Context context) {
        return dirSize(pluginDir(context));
    }
    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) for (File c : f.listFiles()) deleteRecursive(c);
        f.delete();
    }
    private static long dirSize(File f) {
        if (f == null || !f.exists()) return 0;
        long total = 0;
        if (f.isDirectory()) for (File c : f.listFiles()) total += dirSize(c);
        else total += f.length();
        return total;
    }
    /** market.json 里的 url 多为相对路径，补成绝对地址 */
    private static String absoluteUrl(String url) {
        if (TextUtils.isEmpty(url)) return url;
        if (url.startsWith("http://") || url.startsWith("https://")) return url;
        return MARKET_BASE_URL + url.replaceFirst("^\\./", "");
    }
    /** 读取 market.json（兼容旧 repo.json）取 mpv 插件地址，失败则用默认地址 */
    private static String resolveUrl(Context context) {
        try {
            java.util.List<Item> items = listPlugins(context);
            for (Item item : items) {
                if (PLUGIN_ID.equals(item.id) && !TextUtils.isEmpty(item.url)) return absoluteUrl(item.url);
            }
        } catch (Throwable ignored) {
        }
        return DEFAULT_PLUGIN_URL;
    }
    private static void downloadFile(String url, File dest, final Callback callback) throws Exception {
        File parent = dest.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        final Exception[] err = new Exception[1];
        final boolean[] done = new boolean[1];
        Download.create(url, dest).tag(url).start(new Download.Callback() {
            @Override public void progress(int p) { if (callback != null) callback.onProgress(p * 90 / 100); }
            @Override public void success(File file) { synchronized (done) { done[0] = true; done.notifyAll(); } }
            @Override public void error(String msg) { synchronized (done) { err[0] = new Exception(msg); done.notifyAll(); } }
        });
        synchronized (done) {
            long deadline = System.currentTimeMillis() + 10 * 60 * 1000;
            while (!done[0] && err[0] == null) {
                long wait = deadline - System.currentTimeMillis();
                if (wait <= 0) break;
                done.wait(wait);
            }
        }
        if (err[0] != null) throw err[0];
        if (!done[0]) throw new Exception("download timeout");
    }
    private static void unzip(File zip, File dest) throws Exception {
        if (!dest.exists()) dest.mkdirs();
        try (java.util.zip.ZipInputStream zis = new java.util.zip.ZipInputStream(new FileInputStream(zip))) {
            java.util.zip.ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                File out = new File(dest, e.getName());
                if (e.isDirectory()) { out.mkdirs(); continue; }
                File p = out.getParentFile();
                if (p != null && !p.exists()) p.mkdirs();
                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(out)) {
                    byte[] buf = new byte[8192]; int n;
                    while ((n = zis.read(buf)) > 0) fos.write(buf, 0, n);
                }
            }
        }
    }
}
