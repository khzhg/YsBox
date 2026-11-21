package com.fongmi.android.tv.utils;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 临时缓存 spider playerContent 返回的 lrc 歌词，供音乐播放器读取。 */
public final class LyricsCache {

    private static final Map<String, String> CACHE = new ConcurrentHashMap<>();

    private LyricsCache() {
    }

    public static void put(String key, String lrc) {
        if (key == null || lrc == null || lrc.isEmpty()) return;
        CACHE.put(key, lrc);
    }

    public static String get(String key) {
        if (key == null) return null;
        String hit = CACHE.get(key);
        if (hit != null) return hit;
        // 模糊匹配：key 与缓存 url 互相包含（应对直链/带前缀 url 差异）
        for (Map.Entry<String, String> e : CACHE.entrySet()) {
            String k = e.getKey();
            if (k.contains(key) || key.contains(k)) return e.getValue();
        }
        return null;
    }

    public static void remove(String key) {
        if (key != null) CACHE.remove(key);
    }
}
