package com.fongmi.android.tv.ui.lab;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.text.TextUtils;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.server.Server;
import com.github.catvod.Proxy;
import com.github.catvod.utils.Path;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class LabConfig {

    public static final int SOURCE_LOCAL = 1;
    public static final int SOURCE_URL = 2;
    /** 内置模板的默认落地目录，与 lab_template.json 里声明的 root 保持一致。 */
    private static final String TEMPLATE_ROOT = "/storage/emulated/0/WebHTV";
    /** 优先查找目录：YsBox 中的配置优先于默认 WebHTV。 */
    private static final String PREFERRED_ROOT = "/storage/emulated/0/YsBox";

    private static final String PREF = "lab";
    private static final String KEY_SOURCE = "source";
    private static final String KEY_URL = "url";
    private static final String KEY_ROOT = "root";
    private static final String KEY_LOCAL_PATH = "local_path";
    private static final String KEY_FOREGROUND = "foreground";
    private static final String KEY_BATTERY = "battery";
    private static final String KEY_GLOBAL_PROXY = "global_proxy";
    private static final String KEY_GLOBAL_PROXY_PORT = "global_proxy_port";
    private static final String KEY_GLOBAL_PROXY_NO_PROXY = "global_proxy_no_proxy";
    private static final String KEY_GITHUB_MIRROR = "github_mirror";
    private static final String KEY_GITHUB_MIRROR_RESULT = "github_mirror_result";
    private static final String KEY_CUSTOM_PROXIES = "custom_proxies";
    private static final String KEY_NAV_ENTRY = "nav_entry";
    private static final String KEY_IMPORTED = "imported";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private final Gson gson = new Gson();
    private LabModels.LabRoot root;
    private volatile String configRoot;
    private String sourceName = "";
    private String loadError = "";

    private static class Loader {
        static final LabConfig INSTANCE = new LabConfig();
    }

    public static LabConfig get() {
        return Loader.INSTANCE;
    }

    private SharedPreferences sp() {
        return App.get().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    /** 只有本地配置和网络 URL 两种；历史上存过的"内置配置"(0) 一律按本地配置处理。 */
    public int getSource() {
        return sp().getInt(KEY_SOURCE, SOURCE_LOCAL) == SOURCE_URL ? SOURCE_URL : SOURCE_LOCAL;
    }

    public void setSource(int source) {
        sp().edit().putInt(KEY_SOURCE, source).apply();
    }

    public String getUrl() {
        return sp().getString(KEY_URL, "");
    }

    public void setUrl(String url) {
        sp().edit().putString(KEY_URL, url).apply();
    }

    /** 用户手填的根目录，未设置时为空串——设置弹窗直接展示这个值，不带兜底。 */
    public String getRootOverride() {
        return sp().getString(KEY_ROOT, "");
    }

    /**
     * 实际使用的根目录：用户手填 > 配置自带/推断 > 应用私有目录。
     * 最后一级只是保证路径合法（不再回落到其它应用的目录），此时通常还没有可用配置。
     */
    public String getRoot() {
        String override = getRootOverride();
        if (!TextUtils.isEmpty(override)) return override;
        if (configRoot != null && !configRoot.isEmpty()) return configRoot;
        return fallbackRoot();
    }

    private String fallbackRoot() {
        File external = App.get().getExternalFilesDir(null);
        return external == null ? App.get().getFilesDir().getAbsolutePath() : external.getAbsolutePath();
    }

    public void setRoot(String root) {
        sp().edit().putString(KEY_ROOT, root).apply();
    }

    public String getLocalPath() {
        return sp().getString(KEY_LOCAL_PATH, "");
    }

    public void setLocalPath(String path) {
        sp().edit().putString(KEY_LOCAL_PATH, path).apply();
    }

    public boolean getForeground() {
        return sp().getBoolean(KEY_FOREGROUND, false);
    }

    public void setForeground(boolean value) {
        sp().edit().putBoolean(KEY_FOREGROUND, value).apply();
    }

    public boolean getBattery() {
        return sp().getBoolean(KEY_BATTERY, false);
    }

    public void setBattery(boolean value) {
        sp().edit().putBoolean(KEY_BATTERY, value).apply();
    }

    public boolean getNavEntry() {
        return sp().getBoolean(KEY_NAV_ENTRY, false);
    }

    public void setNavEntry(boolean value) {
        sp().edit().putBoolean(KEY_NAV_ENTRY, value).apply();
    }

    public boolean getGlobalProxy() {
        return sp().getBoolean(KEY_GLOBAL_PROXY, false);
    }

    public void setGlobalProxy(boolean value) {
        sp().edit().putBoolean(KEY_GLOBAL_PROXY, value).apply();
    }

    public int getGlobalProxyPort() {
        return sp().getInt(KEY_GLOBAL_PROXY_PORT, 7890);
    }

    public void setGlobalProxyPort(int value) {
        sp().edit().putInt(KEY_GLOBAL_PROXY_PORT, value).apply();
    }

    public String getGlobalProxyNoProxy() {
        return sp().getString(KEY_GLOBAL_PROXY_NO_PROXY, "localhost,127.0.0.1,::1");
    }

    public void setGlobalProxyNoProxy(String value) {
        sp().edit().putString(KEY_GLOBAL_PROXY_NO_PROXY, value).apply();
    }

    /** 已选的 GitHub 加速镜像名；空表示直连。 */
    public String getGitHubMirror() {
        return sp().getString(KEY_GITHUB_MIRROR, "直连 (GitHub)");
    }

    public void setGitHubMirror(String value) {
        sp().edit().putString(KEY_GITHUB_MIRROR, value == null ? "直连 (GitHub)" : value).apply();
    }

    /** 代理测速结果文案（显示在固定卡片胶囊上）。 */
    public String getGitHubMirrorResult() {
        return sp().getString(KEY_GITHUB_MIRROR_RESULT, "");
    }

    public void setGitHubMirrorResult(String value) {
        sp().edit().putString(KEY_GITHUB_MIRROR_RESULT, value == null ? "" : value).apply();
    }

    /** 自定义代理列表，每行 "名称|模板"。 */
    public List<String> getCustomProxies() {
        String raw = sp().getString(KEY_CUSTOM_PROXIES, "");
        List<String> list = new ArrayList<>();
        if (!TextUtils.isEmpty(raw)) {
            for (String line : raw.split("\n")) if (!line.trim().isEmpty()) list.add(line.trim());
        }
        return list;
    }

    public void setCustomProxies(List<String> list) {
        StringBuilder sb = new StringBuilder();
        if (list != null) for (String s : list) if (s != null && !s.trim().isEmpty()) sb.append(s.trim()).append('\n');
        sp().edit().putString(KEY_CUSTOM_PROXIES, sb.toString()).apply();
    }

    public String getSourceName() {
        return sourceName;
    }

    public String getLoadError() {
        return loadError;
    }

    public LabModels.LabRoot getLabRoot() {
        return root;
    }

    public interface LoadCallback {
        void onLoaded(LabModels.LabRoot root);

        void onError(String message);
    }

    public void reload(LoadCallback callback) {
        EXECUTOR.execute(() -> {
            try {
                root = loadSync();
                sourceName = describeSource();
                loadError = "";
                if (callback != null) App.post(() -> callback.onLoaded(root));
            } catch (Exception e) {
                loadError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                if (callback != null) App.post(() -> callback.onError(loadError));
            }
        });
    }

    public LabModels.LabRoot loadSync() throws IOException {
        int source = getSource();
        LabModels.LabRoot root = null;
        if (source == SOURCE_LOCAL) {
            seedTemplate();
            InputStream local = openLocalConfig();
            if (local != null) {
                try {
                    root = parse(readAll(local));
                } finally {
                    local.close();
                }
            } else if (!TextUtils.isEmpty(getLocalPath())) {
                throw new IOException("无法读取本地配置文件: " + getLocalPath());
            }
        } else if (source == SOURCE_URL) {
            String url = mirrorUrl(getUrl());
            if (!TextUtils.isEmpty(url)) {
                try {
                    String text = download(url);
                    saveConfigCache(text);
                    root = parse(text);
                } catch (IOException e) {
                    String cached = readConfigCache();
                    if (cached == null) throw e;
                    root = parse(cached);
                }
            }
        }
        // 没有配置源就保持空清单，只保留已导入的包——不再回落到内置 lab.json。
        if (root == null) root = new LabModels.LabRoot();
        mergeImported(root);
        injectBuiltinApkPlugins(root);
        if (root.lists != null) {
            for (LabModels.Item item : root.lists) {
                if (item != null) applyCommandOverrides(item);
            }
        }
        return root;
    }

    private File configCacheFile() {
        return new File(App.get().getFilesDir(), "lab_cache/lab_config_cache.json");
    }

    private void saveConfigCache(String text) {
        try {
            File file = configCacheFile();
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(text.getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
        }
    }

    private String readConfigCache() {
        File file = configCacheFile();
        if (!file.exists()) return null;
        try (InputStream in = new FileInputStream(file)) {
            return readAll(in);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 首次使用本地配置且一个候选位置都没有 lab.json 时，把内置模板写到磁盘。
     * 写出来的是普通文件，用户可以直接改或替换——不同于"内置配置源"那种改不动的隐式来源。
     */
    private void seedTemplate() {
        if (!TextUtils.isEmpty(getLocalPath())) return;
        try {
            File target = new File(templateRoot(), "lab.json");
            if (target.exists()) return;
            for (String candidate : localCandidates()) {
                if (new File(candidate).exists()) return;
            }
            if (target.getParentFile() != null) target.getParentFile().mkdirs();
            try (InputStream in = App.get().getAssets().open("lab_template.json")) {
                Path.copy(in, target);
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * 模板落地目录：优先用户手填的根目录，否则用模板自己声明的 /storage/emulated/0/WebHTV，
     * 这样用户在文件管理器里能直接找到并编辑它。
     */
    private File templateRoot() {
        String override = getRootOverride();
        return new File(TextUtils.isEmpty(override) ? TEMPLATE_ROOT : override);
    }

    private java.util.List<String> localCandidates() {
        String localPath = getLocalPath();
        java.util.List<String> candidates = new java.util.ArrayList<>();
        if (!TextUtils.isEmpty(localPath)) candidates.add(localPath);
        candidates.add(new File(PREFERRED_ROOT, "lab.json").getAbsolutePath());
        candidates.add(new File(getRoot(), "lab.json").getAbsolutePath());
        candidates.add(new File(TEMPLATE_ROOT, "lab.json").getAbsolutePath());
        candidates.add("/storage/emulated/0/Download/lab.json");
        candidates.add("/storage/emulated/0/Downloads/lab.json");
        candidates.add("/storage/emulated/0/Documents/lab.json");
        candidates.add("/storage/emulated/0/lab.json");
        // 兼容 DsPlayer 插件市场：放在常见目录的 market.json 也能作为配置源被识别
        candidates.add(new File(PREFERRED_ROOT, "market.json").getAbsolutePath());
        candidates.add(new File(getRoot(), "market.json").getAbsolutePath());
        candidates.add(new File(TEMPLATE_ROOT, "market.json").getAbsolutePath());
        candidates.add("/storage/emulated/0/Download/market.json");
        candidates.add("/storage/emulated/0/Downloads/market.json");
        candidates.add("/storage/emulated/0/Documents/market.json");
        candidates.add("/storage/emulated/0/market.json");
        return candidates;
    }

    private InputStream openLocalConfig() throws IOException {
        for (String candidate : localCandidates()) {
            try {
                if (candidate.startsWith("content://")) {
                    InputStream in = App.get().getContentResolver().openInputStream(Uri.parse(candidate));
                    if (in != null) return in;
                } else {
                    File file = new File(candidate);
                    if (file.exists()) return new FileInputStream(file);
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private void mergeImported(LabModels.LabRoot root) {
        List<LabModels.Item> imported = loadImported();
        if (imported.isEmpty()) return;
        if (root.lists == null) root.lists = new java.util.ArrayList<>();
        for (LabModels.Item item : imported) {
            boolean exists = false;
            for (LabModels.Item other : root.lists) {
                if (other.name != null && other.name.equalsIgnoreCase(item.name)) {
                    exists = true;
                    break;
                }
            }
            if (!exists) {
                item.show = true;
                item.available = true;
                root.lists.add(item);
            }
        }
    }

    /**
     * 注入内置的 APK 类型插件（迅雷插件）到独立分类「播放器插件」。
     * 这些条目不依赖用户 lab.json，因此老配置也能看到；若配置里已有同名条目则跳过。
     */
    private void injectBuiltinApkPlugins(LabModels.LabRoot root) {
        if (root == null) return;
        if (root.groups == null) root.groups = new java.util.ArrayList<>();
        if (root.lists == null) root.lists = new java.util.ArrayList<>();
        final String groupId = "player_plugins";
        // 播放器插件分组：放到分组列表最前面（优先于“运行环境”等其它分类）
        LabModels.Group existingGroup = null;
        for (LabModels.Group g : root.groups) {
            if (g != null && groupId.equals(g.id)) { existingGroup = g; break; }
        }
        if (existingGroup == null) {
            root.groups.add(0, group(groupId, "播放器插件", 0));
        } else {
            // 已存在则移动到第 0 位，保证始终排在最前
            root.groups.remove(existingGroup);
            root.groups.add(0, existingGroup);
        }
        // 三个运行时插件条目：迅雷 / BD-J / OCR，统一走 APK 安装流程。
        // 插入顺序用 add(0, ...) 会逆序，故按 OCR -> BD-J -> 迅雷 插入，
        // 最终列表顺序为 迅雷、BD-J、OCR。
        ensurePlugin(root, groupId, LabApkPlugin.THUNDER_NAME, LabApkPlugin.THUNDER_PACKAGE,
                "1.0.6", "6.8 MB",
                "迅雷下载运行时插件，为播放器提供磁力链接 / BT 种子解析播放能力。\n\n点击「下载安装」安装插件；安装后可直接在影视里播放 magnet 磁力链接。");
        ensurePlugin(root, groupId, LabApkPlugin.BDJ_NAME, LabApkPlugin.BDJ_PACKAGE,
                "1.0.2", "39.4 MB",
                "BD-J 蓝光菜单运行时插件（libbluray + OpenJDK 8 Zero），为播放器提供蓝光原盘 / BDMV 的交互式菜单支持。\n\n点击「下载安装」安装插件；安装后可正确显示并操作蓝光碟的选集、花絮等交互菜单。");
        ensurePlugin(root, groupId, LabApkPlugin.OCR_NAME, LabApkPlugin.OCR_PACKAGE,
                "1.0.2", "14.2 MB",
                "字幕 OCR 运行时插件（ML Kit 文字识别），为播放器提供外挂图片字幕的识别能力。\n\n点击「下载安装」安装插件。");
        // 最后插入，显示时排在最前：MPV 已内置一份到 assets，这里是官方在线更新入口。
        ensurePlugin(root, groupId, LabApkPlugin.MPV_NAME, LabApkPlugin.MPV_PACKAGE,
                "1.1.6", "17.6 MB",
                "MPV 播放器内核插件，提供更强的格式兼容与播放能力。\n\n主包已内置该插件，首次启动会引导安装；如需更新到官方最新版，可在此下载安装覆盖。");
        promotePlayerPluginItems(root, groupId);
    }

    /** 查找或新建一个 APK 插件条目，并补齐关键字段（兼容旧版本注入的条目）。 */
    private void ensurePlugin(LabModels.LabRoot root, String groupId, String name, String pkg,
                              String version, String size, String info) {
        LabModels.Item item = null;
        for (LabModels.Item existing : root.lists) {
            if (existing != null && name.equals(existing.name)) { item = existing; break; }
        }
        if (item == null) {
            item = new LabModels.Item();
            item.name = name;
            item.info = info;
            item.available = true;
            item.show = true;
            root.lists.add(0, item);
        }
        // 补齐关键字段：缺 apk_package 会被当成普通 rootfs 条目，卸载/安装走错逻辑。
        item.group = groupId;
        item.version = version;
        item.apk_package = pkg;
        item.downloads = new java.util.ArrayList<>();
        LabModels.Download d = new LabModels.Download();
        d.arch = "arm64-v8a";
        d.version = version;
        d.size = size;
        item.downloads.add(d);
    }

    /** 把指定分组（播放器插件）下的条目按原相对顺序移到 list 最前面。 */
    private void promotePlayerPluginItems(LabModels.LabRoot root, String groupId) {
        if (root == null || root.lists == null) return;
        java.util.List<LabModels.Item> promoted = new java.util.ArrayList<>();
        for (LabModels.Item it : root.lists) {
            if (it != null && groupId.equals(it.group)) promoted.add(it);
        }
        if (promoted.isEmpty()) return;
        root.lists.removeAll(promoted);
        root.lists.addAll(0, promoted);
    }

    public void saveImported(String packageJson) {
        try {
            com.google.gson.JsonObject object = com.google.gson.JsonParser.parseString(packageJson).getAsJsonObject();
            String name = object.has("name") ? object.get("name").getAsString() : String.valueOf(System.currentTimeMillis());
            Map<String, String> map = importedMap();
            map.put(name, packageJson);
            sp().edit().putString(KEY_IMPORTED, gson.toJson(map)).apply();
        } catch (Exception ignored) {
        }
    }

    public List<LabModels.Item> loadImported() {
        List<LabModels.Item> list = new java.util.ArrayList<>();
        for (String json : importedMap().values()) {
            try {
                LabModels.Item item = gson.fromJson(json, LabModels.Item.class);
                if (item != null && item.name != null) list.add(item);
            } catch (Exception ignored) {
            }
        }
        return list;
    }

    private Map<String, String> importedMap() {
        String json = sp().getString(KEY_IMPORTED, "");
        if (json.isEmpty()) return new java.util.HashMap<>();
        try {
            Map<String, String> map = gson.fromJson(json, new com.google.gson.reflect.TypeToken<Map<String, String>>() {
            }.getType());
            return map == null ? new java.util.HashMap<>() : map;
        } catch (Exception e) {
            return new java.util.HashMap<>();
        }
    }

    public void saveUserSettings(String pkg, Map<String, String> values) {
        sp().edit().putString("user_settings_" + pkg, gson.toJson(values)).apply();
    }

    public Map<String, String> loadUserSettings(String pkg) {
        String json = sp().getString("user_settings_" + pkg, "");
        if (json.isEmpty()) return new java.util.HashMap<>();
        try {
            Map<String, String> map = gson.fromJson(json, new com.google.gson.reflect.TypeToken<Map<String, String>>() {
            }.getType());
            return map == null ? new java.util.HashMap<>() : map;
        } catch (Exception e) {
            return new java.util.HashMap<>();
        }
    }

    public void saveCommandOverride(String pkg, String id, String commandJson) {
        Map<String, String> map = commandOverrides(pkg);
        map.put(id, commandJson);
        sp().edit().putString("cmd_overrides_" + pkg, gson.toJson(map)).apply();
    }

    public String getCommandOverride(String pkg, String id) {
        return commandOverrides(pkg).get(id);
    }

    public void removeCommandOverride(String pkg, String id) {
        Map<String, String> map = commandOverrides(pkg);
        map.remove(id);
        sp().edit().putString("cmd_overrides_" + pkg, gson.toJson(map)).apply();
    }

    public void clearCommandOverrides(String pkg) {
        sp().edit().remove("cmd_overrides_" + pkg).apply();
    }

    private Map<String, String> commandOverrides(String pkg) {
        String json = sp().getString("cmd_overrides_" + pkg, "");
        if (json.isEmpty()) return new java.util.HashMap<>();
        try {
            Map<String, String> map = gson.fromJson(json, new com.google.gson.reflect.TypeToken<Map<String, String>>() {
            }.getType());
            return map == null ? new java.util.HashMap<>() : map;
        } catch (Exception e) {
            return new java.util.HashMap<>();
        }
    }

    public void applyCommandOverrides(LabModels.Item item) {
        if (item == null || item.commands == null) return;
        Map<String, String> overrides = commandOverrides(item.name);
        if (!overrides.isEmpty()) {
            for (LabModels.Command command : item.commands) {
                String json = overrides.get(command.id);
                if (json == null) continue;
                try {
                    LabModels.Command override = gson.fromJson(json, LabModels.Command.class);
                    if (override == null) continue;
                    if (override.name != null) command.name = override.name;
                    if (override.description != null) command.description = override.description;
                    if (override.command != null) command.command = override.command;
                    command.auto_execute = override.auto_execute;
                } catch (Exception ignored) {
                }
            }
        }
        Map<String, String> caches = commandCaches(item.name);
        if (!caches.isEmpty()) {
            for (LabModels.Command command : item.commands) {
                String json = caches.get(command.id);
                if (json == null) continue;
                try {
                    com.google.gson.JsonObject cache = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
                    if (cache.has("command") && !cache.get("command").getAsString().isEmpty()) {
                        command.command = cache.get("command").getAsString();
                    }
                    if (cache.has("values") && cache.get("values").isJsonObject()) {
                        Map<String, String> values = gson.fromJson(cache.getAsJsonObject("values"), new TypeToken<Map<String, String>>() {
                        }.getType());
                        if (values != null) command.cachedVariableValues = values;
                    }
                } catch (Exception ignored) {
                }
            }
        }
    }

    public void saveCommandCache(String pkg, String id, Map<String, String> values, String expandedCommand) {
        Map<String, String> map = commandCaches(pkg);
        com.google.gson.JsonObject cache = new com.google.gson.JsonObject();
        cache.addProperty("command", expandedCommand == null ? "" : expandedCommand);
        cache.add("values", gson.toJsonTree(values == null ? new java.util.HashMap<String, String>() : values));
        map.put(id, cache.toString());
        sp().edit().putString("cmd_cache_" + pkg, gson.toJson(map)).apply();
    }

    public void clearCommandCache(String pkg) {
        sp().edit().remove("cmd_cache_" + pkg).apply();
    }

    private Map<String, String> commandCaches(String pkg) {
        String json = sp().getString("cmd_cache_" + pkg, "");
        if (json.isEmpty()) return new java.util.HashMap<>();
        try {
            Map<String, String> map = gson.fromJson(json, new TypeToken<Map<String, String>>() {
            }.getType());
            return map == null ? new java.util.HashMap<>() : map;
        } catch (Exception e) {
            return new java.util.HashMap<>();
        }
    }

    public void saveInstalledVersion(String pkg, String version) {
        sp().edit().putString("installed_" + pkg, version).apply();
    }

    public String getInstalledVersion(String pkg) {
        return sp().getString("installed_" + pkg, "");
    }

    public void clearInstalledVersion(String pkg) {
        sp().edit().remove("installed_" + pkg).apply();
    }

    private LabModels.LabRoot parse(String text) {
        String json = extractJson(text);
        if (json == null) throw new IllegalArgumentException("配置解析失败");
        // 兼容 DsPlayer 官方插件市场 market.json：顶层 plugins[] -> 实验室 lists[]
        LabModels.LabRoot market = parseMarket(json);
        if (market != null) return market;
        LabModels.LabRoot parsed = gson.fromJson(json, LabModels.LabRoot.class);
        if (parsed == null || parsed.lists == null) throw new IllegalArgumentException("配置解析失败");
        if (parsed.root != null && !parsed.root.isEmpty()) configRoot = parsed.root;
        else detectRoot(parsed);
        return parsed;
    }

    /** market.json 官方插件市场默认 base（相对 packages/... 由此补全）。 */
    private static final String MARKET_BASE = "https://raw.githubusercontent.com/hjdhnx/dsplayer-plugin/main/";

    /**
     * 兼容 DsPlayer 插件市场索引：{logo,name,desc,plugins:[{id,name,version,url,platforms,category,...}]}。
     * 转成实验室清单：只保留支持 android 的条目；category 映射为 group；size(字节) 转可读；
     * 相对 url 用当前配置源目录（URL 源）或官方 base 补全。
     */
    private LabModels.LabRoot parseMarket(String json) {
        try {
            JSONObject obj = new JSONObject(json);
            if (!obj.has("plugins")) return null;
            JSONArray plugins = obj.optJSONArray("plugins");
            if (plugins == null) return null;
            String base = marketBase();
            LabModels.LabRoot root = new LabModels.LabRoot();
            root.groups = new java.util.ArrayList<>();
            root.lists = new java.util.ArrayList<>();
            root.groups.add(group("env", "运行环境 / 工具", 1));
            root.groups.add(group("app", "应用 / 插件", 2));
            for (int i = 0; i < plugins.length(); i++) {
                JSONObject p = plugins.optJSONObject(i);
                if (p == null) continue;
                JSONArray platforms = p.optJSONArray("platforms");
                if (platforms != null && platforms.length() > 0) {
                    boolean android = false;
                    for (int k = 0; k < platforms.length(); k++) {
                        if ("android".equalsIgnoreCase(platforms.optString(k))) { android = true; break; }
                    }
                    if (!android) continue;
                }
                LabModels.Item item = new LabModels.Item();
                item.name = p.optString("name", p.optString("id", "插件"));
                item.group = TextUtils.isEmpty(p.optString("category")) ? "app" : p.optString("category");
                item.version = p.optString("version", "");
                // GitHub raw 图标/下载地址走用户选定的加速镜像，避免本机直连
                // raw.githubusercontent.com 失败导致图片加载不出、下载超时。
                item.icon = mirrorUrl(absoluteUrl(p.optString("icon", ""), base));
                item.info = p.optString("desc", "") + (p.has("changelog") ? "\n\n" + p.optString("changelog") : "");
                item.available = true;
                item.show = true;
                LabModels.Download d = new LabModels.Download();
                d.arch = "arm64-v8a";
                d.version = item.version;
                d.url = mirrorUrl(absoluteUrl(p.optString("url", ""), base));
                long size = p.optLong("size", 0);
                d.size = size > 0 ? (size / 1024 / 1024) + " MB" : "";
                item.downloads = new java.util.ArrayList<>();
                item.downloads.add(d);
                root.lists.add(item);
            }
            return root.lists.isEmpty() ? null : root;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private LabModels.Group group(String id, String name, int order) {
        LabModels.Group g = new LabModels.Group();
        g.id = id;
        g.name = name;
        g.order = order;
        return g;
    }

    private String marketBase() {
        // URL 源：用配置 URL 所在目录作为 base（market.json 与 packages/ 同级）
        String url = getUrl();
        if (!TextUtils.isEmpty(url)) {
            int slash = url.lastIndexOf('/');
            if (slash > 0) return url.substring(0, slash + 1);
        }
        return MARKET_BASE;
    }

    private static String absoluteUrl(String url, String base) {
        if (TextUtils.isEmpty(url)) return "";
        if (url.startsWith("http://") || url.startsWith("https://")) return url;
        return base + url;
    }

    /** 按用户选定的 GitHub 镜像改写 raw/release 链接（直连或空则原样返回）。 */
    private String mirrorUrl(String url) {
        if (TextUtils.isEmpty(url)) return url;
        return GitHubMirror.apply(getGitHubMirror(), url);
    }

    private static String extractJson(String text) {
        if (text == null) return null;
        String trimmed = text.trim();
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) return trimmed;
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("```json\\s*([\\s\\S]*?)\\s*```").matcher(trimmed);
        if (matcher.find()) return matcher.group(1).trim();
        int start = trimmed.indexOf('{');
        int end = trimmed.lastIndexOf('}');
        if (start >= 0 && end > start) return trimmed.substring(start, end + 1);
        return null;
    }

    private void detectRoot(LabModels.LabRoot parsed) {
        if (parsed == null || parsed.lists == null) return;
        java.util.Map<String, Integer> counts = new java.util.HashMap<>();
        for (LabModels.Item item : parsed.lists) {
            if (item.downloads != null) {
                for (LabModels.Download download : item.downloads) {
                    score(counts, download.url);
                    score(counts, download.liburl);
                }
            }
            if (item.commands != null) {
                for (LabModels.Command command : item.commands) {
                    score(counts, command.command);
                    if (command.download != null) score(counts, command.download.url);
                    if (command.variables != null) {
                        for (LabModels.Variable variable : command.variables) score(counts, variable.defaultValue);
                    }
                }
            }
        }
        String best = null;
        int bestScore = 0;
        for (java.util.Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (entry.getValue() > bestScore) {
                best = entry.getKey();
                bestScore = entry.getValue();
            }
        }
        if (best != null) configRoot = "/storage/emulated/0/" + best;
    }

    private void score(java.util.Map<String, Integer> counts, String text) {
        if (text == null) return;
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("(?:/file/|/storage/emulated/0/)([A-Za-z0-9_\\-]+)/").matcher(text);
        while (matcher.find()) {
            String base = matcher.group(1);
            if (isCommonDir(base)) continue;
            counts.put(base, counts.getOrDefault(base, 0) + 1);
        }
    }

    private boolean isCommonDir(String base) {
        return "Download".equals(base)
                || "Downloads".equals(base)
                || "Documents".equals(base)
                || "TV".equals(base)
                || "DCIM".equals(base)
                || "Android".equals(base)
                || "Pictures".equals(base)
                || "Music".equals(base)
                || "Movies".equals(base);
    }

    private String describeSource() {
        int key = getSource() == SOURCE_URL ? com.fongmi.android.tv.R.string.lab_source_url : com.fongmi.android.tv.R.string.lab_source_local;
        return App.get().getString(key);
    }

    public static String serverPort() {
        int port = Proxy.getPort();
        if (port <= 0) {
            Server.get().start();
            port = Proxy.getPort();
        }
        return String.valueOf(port > 0 ? port : 9978);
    }

    public static String dataPath() {
        return LabConfig.get().getRoot();
    }

    private static String download(String url) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "WebHTV-Lab");
        try (InputStream in = conn.getInputStream()) {
            return readAll(in);
        } finally {
            conn.disconnect();
        }
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int len;
        while ((len = in.read(buf)) != -1) out.write(buf, 0, len);
        return out.toString(StandardCharsets.UTF_8.name());
    }
}
