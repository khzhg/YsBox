package com.github.catvod.utils;

import android.content.SharedPreferences;

/**
 * 插件内的 catvod Prefers 替身。
 * 迅雷用它在本地保存 peerId（phoneId5）与 seq_id，
 * 原本走 catvod 的全局 SharedPreferences，这里改成插件自己的私有 sp。
 */
public final class Prefers {

    private static final String FILE = "thunder_plugin";

    private Prefers() {
    }

    private static SharedPreferences sp() {
        return com.ysbox.thunder.PluginEnv.get().getSharedPreferences(FILE, 0);
    }

    public static String getString(String key) {
        return sp().getString(key, "");
    }

    public static String getString(String key, String def) {
        return sp().getString(key, def);
    }

    public static void put(String key, String value) {
        sp().edit().putString(key, value).apply();
    }

    public static int getInt(String key, int def) {
        return sp().getInt(key, def);
    }

    public static void put(String key, int value) {
        sp().edit().putInt(key, value).apply();
    }

    public static boolean getBoolean(String key, boolean def) {
        return sp().getBoolean(key, def);
    }

    public static void put(String key, boolean value) {
        sp().edit().putBoolean(key, value).apply();
    }
}
