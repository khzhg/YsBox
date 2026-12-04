package com.fongmi.android.tv.utils;

import com.github.catvod.utils.Prefers;

import java.util.HashMap;
import java.util.Map;

/**
 * 源自定义分类覆盖：保存 siteKey -> 类型（novel/comic/music/drama）。
 * 优先级高于自动识别；空/未知表示不覆盖。
 */
public final class SiteKindOverride {
    private static final String KEY = "site_kind_override_json";

    private SiteKindOverride() {}

    /** 取某源的自定义类型；没有覆盖返回 null */
    public static String get(String siteKey) {
        if (siteKey == null || siteKey.isEmpty()) return null;
        try {
            Map<String, String> map = load();
            String v = map.get(siteKey);
            return (v == null || v.isEmpty() || "default".equals(v)) ? null : v;
        } catch (Throwable e) {
            SilentCatch.on(e);
            return null;
        }
    }

    /** 设置某源的自定义类型；kind 为 null/default 表示清除覆盖 */
    public static void set(String siteKey, String kind) {
        if (siteKey == null || siteKey.isEmpty()) return;
        try {
            Map<String, String> map = load();
            if (kind == null || kind.isEmpty() || "default".equals(kind)) map.remove(siteKey);
            else map.put(siteKey, kind);
            Prefers.put(KEY, new com.google.gson.Gson().toJson(map));
        } catch (Throwable e) {
            SilentCatch.on(e);
        }
    }

    /** 清空所有自定义分类 */
    public static void clearAll() {
        try {
            Prefers.put(KEY, "");
        } catch (Throwable e) {
            SilentCatch.on(e);
        }
    }

    public static int count() {
        try {
            int n = 0;
            for (String v : load().values()) if (v != null && !v.isEmpty() && !"default".equals(v)) n++;
            return n;
        } catch (Throwable e) {
            SilentCatch.on(e);
            return 0;
        }
    }

    private static Map<String, String> load() {
        String json = Prefers.getString(KEY);
        if (json == null || json.isEmpty()) return new HashMap<>();
        try {
            Map<String, String> map = new com.google.gson.Gson().fromJson(json,
                    new com.google.gson.reflect.TypeToken<Map<String, String>>() {}.getType());
            return map == null ? new HashMap<>() : map;
        } catch (Throwable e) {
            return new HashMap<>();
        }
    }
}