package com.fongmi.android.tv.ui.lab;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.event.ConfigEvent;
import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.impl.Callback;
import com.fongmi.android.tv.utils.Notify;

import java.util.concurrent.atomic.AtomicBoolean;

/** php 轻量服务器启动后，重新加载站点配置并刷新首页（服务器起来前请求必然失败）。 */
public final class LabReload {

    private LabReload() { }

    /** 在 onOutput 中调用；用 announced 保证只触发一次。 */
    public static boolean onServerFirstOutput(AtomicBoolean announced, String text) {
        if (announced == null || announced.get()) return false;
        if (text == null || text.trim().isEmpty()) return false;
        if (!announced.compareAndSet(false, true)) return false;
        Notify.show("PHP 轻量服务器已启动，正在加载站点 ...");
        reload();
        return true;
    }

    /**
     * php 服务启动后重载接口：不依赖 stdout 输出，也不写死端口。
     * 采用轮询重试——服务器可能还在绑定端口，失败则隔一会再试，直到成功或达到次数上限。
     */
    public static void scheduleReloadAfterServerStart() {
        scheduleReloadAfterServerStart(false);
    }

    /**
     * php 服务启动后重载接口。silent=true 时完全复用长按 logo 的静默重载路径。
     * 延迟 1.5s 等 php -S 绑定端口后，从主线程发起（与长按 logo 完全一致）。
     * 递归防护交给 LabAutoStart 的 PHP_RELOADED 标志，这里不再用 suppress。
     */
    public static void scheduleReloadAfterServerStart(boolean silent) {
        App.post(() -> reload("接口数据", silent), 1500);
    }

    public static void reload() {
        reload("PHP 站点数据");
    }

    /** 重新加载站点配置并刷新首页；label 用于 Toast 文案。 */
    public static void reload(final String label) {
        reload(label, false);
    }

    /** silent=true 时不弹任何 Toast（长按 logo 静默重载）。 */
    public static void reload(final String label, final boolean silent) {
        if (!silent) Notify.show("正在重新加载" + label + " ...");
        App.post(() -> {
            try {
                VodConfig.get().init().load(new Callback() {
                    @Override public void success(String result) {
                        if (!silent) Notify.show(label + "已加载");
                        // postEvent() 已发 ConfigEvent.vod() -> RefreshEvent.home() 完成刷新。
                        // 这里补一次即时刷新兜底（postEvent 受 taskId 竞争可能被跳过），
                        // 不再发 ConfigEvent.common()、不做延迟二次刷新，
                        // 避免数据刚显示又被 mAdapter.clear() 重载造成闪烁。
                        RefreshEvent.home();
                    }
                    @Override public void error(String message) {
                        if (!silent) Notify.show(label + "加载失败: " + message);
                    }
                });
            } catch (Throwable t) {
                if (!silent) Notify.show(label + "加载异常: " + (t.getMessage() == null ? t.toString() : t.getMessage()));
            }
        });
    }
}
