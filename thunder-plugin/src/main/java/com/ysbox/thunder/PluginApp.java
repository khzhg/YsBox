package com.ysbox.thunder;

import android.app.Application;

/** 插件 Application：只负责把 Context 交给迅雷 SDK。 */
public class PluginApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        PluginEnv.init(this);
    }
}
