package com.fongmi.android.tv.utils;
import com.github.catvod.utils.Prefers;
/**
 * 小说直达识别设置：插件文件名 / 分类名 / 标题命中关键词即直接从分类页进小说阅读器。
 * 与短剧/音乐分流同口径（ShortDramaDetectSetting / MusicDetectSetting）。
 */
public final class NovelDetectSetting {
    private static final String KEY_KEYWORDS = "novel_detect_keywords";
    /** 默认链接标识：pics: */
    private static final String DEFAULT_KEYWORDS = "小说,阅读,[读],书";
    private NovelDetectSetting() {
    }
    public static String getKeywords() {
        String v = Prefers.getString(KEY_KEYWORDS);
        return v == null || v.isEmpty() ? DEFAULT_KEYWORDS : v;
    }
    public static void putKeywords(String keywords) {
        Prefers.put(KEY_KEYWORDS, keywords == null ? "" : keywords.trim());
    }
    public static String getDefaultKeywords() {
        return DEFAULT_KEYWORDS;
    }
    public static void reset() {
        Prefers.put(KEY_KEYWORDS, DEFAULT_KEYWORDS);
    }
    /** 名称是否命中小说关键词（逗号/空格/分号分隔，不区分大小写）。 */
    public static boolean matches(String name) {
        if (name == null || name.isEmpty()) return false;
        String n = name.toLowerCase();
        String[] keys = getKeywords().toLowerCase().split("[,，\\s;；]+");
        for (String k : keys) {
            if (!k.isEmpty() && n.contains(k)) return true;
        }
        return false;
    }
}