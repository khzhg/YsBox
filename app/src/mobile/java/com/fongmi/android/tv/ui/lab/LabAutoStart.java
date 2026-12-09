package com.fongmi.android.tv.ui.lab;

import android.content.Context;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Site;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

public final class LabAutoStart {

    private static final AtomicBoolean STARTED = new AtomicBoolean(false);
    /** 防止并发重复探测/下载：探测进行中置位。 */
    private static final AtomicBoolean PHP_CHECKING = new AtomicBoolean(false);
    /** 是否已经为 php 静默重载过一次；开机/首次需要重载，后续加载接口则跳过（方案A）。 */
    private static final AtomicBoolean PHP_RELOADED = new AtomicBoolean(false);


    private LabAutoStart() {
    }

    /**
     * 配置加载完成后调用（开机 or 重新加载接口都会走到）。
     * 逻辑：检测 .php 源 → 判断 php 环境 → 没装则提示下载 → 装了/已有则确保服务器运行 → 重新加载接口。
     * 已有环境时静默处理，不弹安装提示。
     */
    public static void onConfigLoaded(Context context) {
        onConfigLoaded(context, true);
    }

    /** allowReload=false 时只确保环境/服务器，绝不重载接口（开机路径用）。 */
    public static void onConfigLoaded(Context context, final boolean allowReload) {
        if (!PHP_CHECKING.compareAndSet(false, true)) return; // 正在探测，防并发
        new Thread(() -> {
            try {
                // 1) 检测是否存在 .php 源
                java.util.List<Site> sites = VodConfig.get().getSites();
                boolean hasPhp = false;
                if (sites != null) {
                    for (Site site : sites) {
                        if (site == null) continue;
                        String api = site.getApi();
                        if (api != null && api.toLowerCase(java.util.Locale.ROOT).contains(".php")) {
                            hasPhp = true;
                            break;
                        }
                    }
                }
                if (!hasPhp) { PHP_CHECKING.set(false); return; } // 无 php 源，直接返回
                // 2) 找到 php 环境包
                LabModels.LabRoot root = LabConfig.get().loadSync();
                if (root == null || root.lists == null) { PHP_CHECKING.set(false); return; }
                final LabModels.Item[] php = {null};
                for (LabModels.Item item : root.lists) {
                    if (item != null && "php".equals(item.name)) { php[0] = item; break; }
                }
                if (php[0] == null) { PHP_CHECKING.set(false); return; }
                // 3) 判断环境是否已安装
                boolean installed = LabEnv.installed(context, php[0]);
                if (!installed) {
                    // 没有环境：提示下载
                    com.fongmi.android.tv.utils.Notify.show("检测到 PHP 站点，正在自动安装运行环境 ...");
                    LabEnv.install(context, php[0], new LabEnv.InstallCallback() {
                        @Override public void onProgress(String message) { }
                        @Override public void onDone() {
                            com.fongmi.android.tv.utils.Notify.show("PHP 安装完成，正在启动轻量服务器 ...");
                            startPhpAndReload(context, php[0], allowReload);
                        }
                        @Override public void onError(String message) {
                            PHP_CHECKING.set(false);
                            com.fongmi.android.tv.utils.Notify.show("PHP 安装失败: " + (message == null ? "未知错误" : message));
                        }
                    });
                } else {
                    // 已有环境：静默启动服务器（如未启动）；是否重载由 allowReload 决定
                    startPhpAndReload(context, php[0], allowReload);
                }
            } catch (Throwable t) {
                PHP_CHECKING.set(false);
            }
        }).start();
    }

    /** 确保 php 服务器运行（未运行则启动），然后重新加载接口。 */
    /** 确保 php 服务器运行；仅在需要时静默重载一次，之后不再重复（方案A）。 */
    private static void startPhpAndReload(Context context, LabModels.Item php, boolean allowReload) {
        boolean needStart = false;
        if (php.commands != null) {
            for (LabModels.Command command : php.commands) {
                if (!command.auto_execute) continue;
                if (!command.isSupported(LabEnv.appVersionCode(context))) continue;
                String key = php.name + "/" + command.id;
                if (!LabRunner.isRunning(key)) { needStart = true; break; }
            }
        }
        // 服务器早已在运行 → 开机第一次 load 已经用上了它、数据已出来，
        // 绝不再重载（重载会 mAdapter.clear() 导致"数据出来了又刷新"）。
        if (!needStart) {
            PHP_CHECKING.set(false);
            return;
        }
        try {
            if (needStart) {
                for (LabModels.Command command : php.commands) {
                    if (!command.auto_execute) continue;
                    if (!command.isSupported(LabEnv.appVersionCode(context))) continue;
                    String key = php.name + "/" + command.id;
                    if (!LabRunner.isRunning(key)) {
                        java.util.Map<String, String> vars = defaults(command);
                        if (command.cachedVariableValues != null) vars.putAll(command.cachedVariableValues);
                        LabRunner.run(context, php, command, vars, new LabRunner.OutputListener() {
                            @Override public void onOutput(String text) { }
                            @Override public void onExit(int code) {
                                PHP_RELOADED.set(false); // 服务器退出后允许下次重载
                                com.fongmi.android.tv.utils.Notify.show("PHP 轻量服务器已退出 (code=" + code + ")");
                                LabRefreshEvent.post("php");
                            }
                        });
                    }
                }
            }
        } finally {
            PHP_CHECKING.set(false);
        }
        // 仅当允许重载、且确实是「刚启动服务器」时才重载一次：
        // 此时第一次 load 时服务器还没起来，数据可能为空。silent 静默。
        if (!allowReload) return;
        PHP_RELOADED.set(true);
        LabReload.scheduleReloadAfterServerStart(true);
    }

    /**
     * 开机早期调用：只负责确保 php 环境已安装、服务器已启动，绝不触发接口重载。
     * 重载会 mAdapter.clear() 造成首页"数据出来又刷新"，开机阶段应完全避免：
     * 服务器就绪后，正常的那次配置 load 会自然用上它并加载出数据。
     */
    public static void ensurePhpForSites(Context context) {
        onConfigLoaded(context, false);
    }

    public static void start(Context context) {
        if (!STARTED.compareAndSet(false, true)) return;
        new Thread(() -> {
            try {
                LabProcManager.recover();
                LabProcManager.updateService();
                LabModels.LabRoot root = LabConfig.get().loadSync();
                if (root == null || root.lists == null) return;
                LabEnv.syncVodPlusAssets(context);
                for (LabModels.Item item : root.lists) {
                    if (item == null || item.name == null) continue;
                    if (item.auto_install && item.available && !LabEnv.installed(context, item)) {
                        LabEnv.install(context, item, null);
                    }
                }
                for (LabModels.Item item : root.lists) {
                    if (item == null) continue;
                    if (!LabEnv.installed(context, item)) continue;
                    if (item.commands != null) {
                        for (LabModels.Command command : item.commands) {
                            if (!command.auto_execute) continue;
                            if (!command.isSupported(LabEnv.appVersionCode(context))) continue;
                            String key = item.name + "/" + command.id;
                            if (LabRunner.isRunning(key)) continue;
                            java.util.Map<String, String> vars = defaults(command);
                            if (command.cachedVariableValues != null) vars.putAll(command.cachedVariableValues);
                            LabRunner.run(context, item, command, vars, new LabRunner.OutputListener() {
                                @Override public void onOutput(String text) { }
                                @Override public void onExit(int code) { }
                            });
                        }
                    }
                    for (LabCustomCommands.CustomCommand custom : LabCustomCommands.list(item.name)) {
                        if (!custom.autoExecute) continue;
                        String key = item.name + "/" + (custom.id != null ? custom.id : "custom_" + System.currentTimeMillis());
                        LabRunner.runCustom(context, item, custom.command, new HashMap<>(), key, noop());
                    }
                }
            } catch (Exception ignored) {
            }
        }).start();
    }

    private static Map<String, String> defaults(LabModels.Command command) {
        Map<String, String> vars = new HashMap<>();
        if (command.variables != null) {
            for (LabModels.Variable variable : command.variables) {
                if (variable.defaultValue != null) vars.put(variable.key, variable.defaultValue);
            }
        }
        return vars;
    }

    private static LabRunner.OutputListener noop() {
        return new LabRunner.OutputListener() {
            @Override
            public void onOutput(String text) {
            }

            @Override
            public void onExit(int code) {
            }
        };
    }
}
