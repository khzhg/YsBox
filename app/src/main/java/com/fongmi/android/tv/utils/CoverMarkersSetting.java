package com.fongmi.android.tv.utils;
import com.github.catvod.utils.Prefers;
/**
 * 详情页播放层封面判断设置：播放链接含任意标识（默认 pics,novel）即让播放层只显示封面。
 * 与其他识别设置相互独立，可自定义、逗号分隔。
 */
public final class CoverMarkersSetting {
    private static final String KEY_MARKERS = "novel_cover_markers";
    /** 默认链接标识：pics,novel */
    private static final String DEFAULT_MARKERS = "pics,novel";
    private CoverMarkersSetting() {
    }
    public static String getMarkers() {
        String v = Prefers.getString(KEY_MARKERS);
        return v == null || v.isEmpty() ? DEFAULT_MARKERS : v;
    }
    public static void putMarkers(String markers) {
        Prefers.put(KEY_MARKERS, markers == null ? "" : markers.trim());
    }
    public static String getDefaultMarkers() {
        return DEFAULT_MARKERS;
    }
    public static void reset() {
        Prefers.put(KEY_MARKERS, DEFAULT_MARKERS);
    }
    /** 播放链接是否命中封面标识（逗号/空格/分号分隔，不区分大小写，按包含匹配）。 */
    public static boolean matches(String value) {
        if (value == null || value.isEmpty()) return false;
        String n = value.toLowerCase();
        String[] keys = getMarkers().toLowerCase().split("[,，\\s;；]+");
        for (String k : keys) {
            if (!k.isEmpty() && n.contains(k)) return true;
        }
        return false;
    }
}