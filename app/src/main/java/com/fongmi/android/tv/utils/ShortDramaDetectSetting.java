package com.fongmi.android.tv.utils;

import com.github.catvod.utils.Prefers;

/**
 * 短剧识别设置：标题/插件文件名/分类名命中关键词即进入短剧播放器（不区分大小写）。
 * 仿 MusicDetectSetting。
 */
public final class ShortDramaDetectSetting {
    private static final String KEY_KEYWORDS = "short_drama_detect_keywords";
    /** 默认关键词：短剧、[短]、漫剧（逗号分隔） */
    private static final String DEFAULT_KEYWORDS = "短剧,[短],漫剧";

    private ShortDramaDetectSetting() {
    }

    /** 获取自定义关键词（逗号/空格分隔），未设置时返回默认值 */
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

    /** 重置关键词为默认值 */
    public static void reset() {
        Prefers.put(KEY_KEYWORDS, DEFAULT_KEYWORDS);
    }

    /** 名称是否命中短剧关键词（逗号/空格分隔，不区分大小写） */
    public static boolean matches(String name) {
        if (name == null || name.isEmpty()) return false;
        String n = name.toLowerCase();
        String[] keys = getKeywords().toLowerCase().split("[,，\\s]+");
        for (String k : keys) {
            if (!k.isEmpty() && n.contains(k)) return true;
        }
        return false;
    }
}
