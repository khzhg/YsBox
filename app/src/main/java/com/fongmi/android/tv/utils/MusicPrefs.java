package com.fongmi.android.tv.utils;

import android.content.Context;
import android.content.SharedPreferences;

/** 音乐播放器持久化：断点续播 / 歌词校准 / 播放历史 / AB 循环 / 歌词缓存。 */
public final class MusicPrefs {
    private static final String P = "music";
    private static SharedPreferences sp(Context c) { return c.getSharedPreferences(P, Context.MODE_PRIVATE); }

    private static String posKey(String url) { return "pos_" + url.hashCode(); }
    public static void savePosition(Context c, String url, long ms) { if (url != null) sp(c).edit().putLong(posKey(url), ms).apply(); }
    public static long getPosition(Context c, String url) { return url == null ? 0 : sp(c).getLong(posKey(url), 0); }
    public static void clearPosition(Context c, String url) { if (url != null) sp(c).edit().remove(posKey(url)).apply(); }

    /**
     * 按「稳定歌曲标识」存取断点（用于直链带临时签名、每次解析 URL 都会变化的场景）。
     * 与上面的 url 版本分开存放，互不干扰。
     */
    private static String songPosKey(String sig) { return "spos_" + sig.hashCode(); }
    public static void saveSongPosition(Context c, String sig, long ms) { if (sig != null) sp(c).edit().putLong(songPosKey(sig), ms).apply(); }
    public static long getSongPosition(Context c, String sig) { return sig == null ? 0 : sp(c).getLong(songPosKey(sig), 0); }
    public static void clearSongPosition(Context c, String sig) { if (sig != null) sp(c).edit().remove(songPosKey(sig)).apply(); }

    private static String offKey(String sig) { return "lrcoff_" + sig.hashCode(); }
    public static void saveLyricOffset(Context c, String sig, long ms) { sp(c).edit().putLong(offKey(sig), ms).apply(); }
    public static long getLyricOffset(Context c, String sig) { return sig == null ? 0 : sp(c).getLong(offKey(sig), 0); }

    public static final String HISTORY = "music_history";
    /** 兼容旧调用：只记标题（无集名） */
    public static void addHistory(Context c, String url, String title) {
        addHistory(c, url, title, null);
    }
    /**
     * 记历史：url + 剧名 + 选集名。
     * 短剧/有声书场景同时有剧名(title)和集名(episode)，历史项显示「剧名 + 选集」；
     * 普通音乐没有集名，episode 传 null，回退回只显示歌名。
     * 存储三段用 \t 分隔，兼容只有两段的旧数据（getHistory 读时集名补空）。
     */
    public static void addHistory(Context c, String url, String title, String episode) {
        if (url == null) return;
        java.util.LinkedHashMap<String, String[]> map = new java.util.LinkedHashMap<>();
        for (String line : sp(c).getString(HISTORY, "").split("\n")) {
            String[] parts = line.split("\t", -1);
            if (parts.length >= 2) map.put(parts[0], new String[]{parts[1], parts.length >= 3 ? parts[2] : ""});
        }
        map.remove(url);
        java.util.LinkedHashMap<String, String[]> out = new java.util.LinkedHashMap<>();
        out.put(url, new String[]{title == null ? "" : title, episode == null ? "" : episode});
        int n = 0;
        for (java.util.Map.Entry<String, String[]> e : map.entrySet()) { if (n++ >= 99) break; out.put(e.getKey(), e.getValue()); }
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String, String[]> e : out.entrySet())
            sb.append(e.getKey()).append('\t').append(e.getValue()[0]).append('\t').append(e.getValue()[1]).append('\n');
        sp(c).edit().putString(HISTORY, sb.toString()).apply();
    }
    /** 兼容返回三元数组 {url, 剧名/歌名, 选集名}；旧数据只有两段时选集名为空串。 */
    public static java.util.List<String[]> getHistory(Context c) {
        java.util.List<String[]> list = new java.util.ArrayList<>();
        for (String line : sp(c).getString(HISTORY, "").split("\n")) {
            String[] parts = line.split("\t", -1);
            if (parts.length >= 2) list.add(new String[]{parts[0], parts[1], parts.length >= 3 ? parts[2] : ""});
        }
        return list;
    }
    /**
     * 历史项显示文本：剧名 + 选集。剧名过长时省略中间，保证末尾选集名完整可见。
     * 例：「这是一个非常非常长的连续剧名字」+「第12集」→「这是一个非常…的连续剧名字 第12集」
     */
    public static String historyLabel(String title, String episode, int max) {
        if (episode == null || episode.isEmpty()) return title == null ? "" : title;
        if (title == null || title.isEmpty()) return episode;
        String full = title + " " + episode;
        if (full.length() <= max) return full;
        int budget = max - episode.length() - 2; // 预留空格 + 省略号
        if (budget < 4) return "…" + episode;
        int head = budget * 2 / 3, tail = budget - head;
        return title.substring(0, head) + "…" + title.substring(title.length() - tail) + " " + episode;
    }
    public static void clearHistory(Context c) { sp(c).edit().remove(HISTORY).apply(); }

    public static void setAB(Context c, String url, long a, long b) { sp(c).edit().putLong("ab_a_" + url.hashCode(), a).putLong("ab_b_" + url.hashCode(), b).apply(); }
    public static long[] getAB(Context c, String url) {
        if (url == null) return null;
        long a = sp(c).getLong("ab_a_" + url.hashCode(), -1);
        long b = sp(c).getLong("ab_b_" + url.hashCode(), -1);
        return a >= 0 && b > a ? new long[]{a, b} : null;
    }
    public static void clearAB(Context c, String url) { if (url != null) sp(c).edit().remove("ab_a_" + url.hashCode()).remove("ab_b_" + url.hashCode()).apply(); }

    private static String lrcKey(String sig) { return "lrccache_" + sig.hashCode(); }
    public static void cacheLyric(Context c, String sig, String lrc) { if (sig != null && lrc != null) sp(c).edit().putString(lrcKey(sig), lrc).apply(); }
    public static String getCachedLyric(Context c, String sig) { return sig == null ? null : sp(c).getString(lrcKey(sig), null); }

    private MusicPrefs() {}
}
