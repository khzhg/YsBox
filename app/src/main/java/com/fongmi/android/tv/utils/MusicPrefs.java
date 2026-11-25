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
    public static void addHistory(Context c, String url, String title) {
        if (url == null) return;
        java.util.LinkedHashMap<String, String> map = new java.util.LinkedHashMap<>();
        for (String line : sp(c).getString(HISTORY, "").split("\n")) {
            int t = line.indexOf('\t');
            if (t > 0) map.put(line.substring(0, t), line.substring(t + 1));
        }
        map.remove(url);
        java.util.LinkedHashMap<String, String> out = new java.util.LinkedHashMap<>();
        out.put(url, title == null ? "" : title);
        int n = 0;
        for (java.util.Map.Entry<String, String> e : map.entrySet()) { if (n++ >= 99) break; out.put(e.getKey(), e.getValue()); }
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String, String> e : out.entrySet()) sb.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
        sp(c).edit().putString(HISTORY, sb.toString()).apply();
    }
    public static java.util.List<String[]> getHistory(Context c) {
        java.util.List<String[]> list = new java.util.ArrayList<>();
        for (String line : sp(c).getString(HISTORY, "").split("\n")) {
            int t = line.indexOf('\t');
            if (t > 0) list.add(new String[]{line.substring(0, t), line.substring(t + 1)});
        }
        return list;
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
