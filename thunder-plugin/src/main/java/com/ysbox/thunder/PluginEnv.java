package com.ysbox.thunder;

import android.app.Application;
import android.content.Context;

/**
 * 插件进程的全局 Context 持有者。
 * <p>
 * 迅雷 SDK 内部需要 {@code Context}（用于 FilesDir 路径、SharedPreferences），
 * 但它是静态初始化，拿不到 Service 实例，因此用 Application 级别持有。
 */
public final class PluginEnv {

    private static volatile Context context;

    private PluginEnv() {
    }

    public static void init(Application app) {
        context = app.getApplicationContext();
    }

    public static Context get() {
        Context ctx = context;
        if (ctx == null) throw new IllegalStateException("PluginEnv 未初始化（PluginApp.onCreate 未执行？）");
        return ctx;
    }
}
