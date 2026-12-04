package com.fongmi.android.tv.utils;

import com.github.catvod.utils.Prefers;

/**
 * 漫画直达识别设置：插件文件名 / 分类名 / 标题命中关键词即直接从分类页进漫画阅读器。
 * 与小说/短剧/音乐分流同口径（NovelDetectSetting / ShortDramaDetectSetting / MusicDetectSetting）。
 */
public final class ComicDetectSetting {

    private static final String KEY_KEYWORDS = "comic_detect_keywords";

    /** 默认关键词：漫画 / 漫 / 条漫 / 韩漫 / 日漫 等常见叫法。 */
    private static final String DEFAULT_KEYWORDS = "漫画,漫,条漫,韩漫,日漫,[漫],manga,comic";

    private ComicDetectSetting() {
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

    /** 名称是否命中漫画关键词（逗号/空格/分号分隔，不区分大小写）。 */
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