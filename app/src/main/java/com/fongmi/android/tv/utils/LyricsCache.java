package com.fongmi.android.tv.utils;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 临时缓存 spider playerContent 返回的 lrc 歌词，供音乐播放器读取。
 * 只做精确匹配，避免把 A 首歌的歌词串给 B 首歌；带容量上限，防止长期积累误命中。
 */
public final class LyricsCache {

    /** 最多缓存 200 条，超出后淘汰最早插入的 */
    private static final int MAX_ENTRIES = 200;
    private static final Map<String, String> CACHE = new LinkedHashMap<String, String>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
            return size() > MAX_ENTRIES;
        }
    };

    private LyricsCache() {
    }

    public static void put(String key, String lrc) {
        if (key == null || lrc == null || lrc.isEmpty()) return;
        synchronized (CACHE) {
            CACHE.put(key, lrc);
        }
    }

    /**
     * 只做精确匹配。旧版用 key 互相包含做模糊匹配，短 key（如"第1集"/"正片"）
     * 会误命中别的歌，导致视频/歌曲加载错误歌词，已移除。
     */
    public static String get(String key) {
        return getExact(key);
    }

    /** 精确匹配（get 的别名，语义更明确） */
    public static String getExact(String key) {
        if (key == null) return null;
        synchronized (CACHE) {
            return CACHE.get(key);
        }
    }

    public static void remove(String key) {
        if (key == null) return;
        synchronized (CACHE) {
            CACHE.remove(key);
        }
    }

    public static void clear() {
        synchronized (CACHE) {
            CACHE.clear();
        }
    }
}
