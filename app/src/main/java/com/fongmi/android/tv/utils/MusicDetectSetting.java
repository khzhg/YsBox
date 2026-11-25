package com.fongmi.android.tv.utils;

import com.github.catvod.utils.Prefers;

/**
 * 音乐识别设置：仿短剧识别，支持自定义关键词。
 * 文件名/标题/URL 命中关键词即进入音乐播放器（不区分大小写）。
 */
public final class MusicDetectSetting {

    private static final String KEY_KEYWORDS = "music_detect_keywords";
    /** 默认关键词：[听]、音乐（逗号分隔） */
    private static final String DEFAULT_KEYWORDS = "[听],音乐";

    private MusicDetectSetting() {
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

    /** 名称是否命中音乐关键词（逗号/空格/分号分隔，不区分大小写）。 */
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
