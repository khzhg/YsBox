package com.github.catvod;

import android.content.Context;

/**
 * 插件内的 catvod Init 替身（仅提供 context()）。
 * 迅雷 XLDownloadManager 构造时调用 Init.context() 拿 FilesDir。
 */
public final class Init {

    private Init() {
    }

    public static Context context() {
        return com.ysbox.thunder.PluginEnv.get();
    }
}
