package com.fongmi.android.tv.utils;

import com.github.catvod.utils.Prefers;

/**
 * 音乐识别设置：关键词 + 音乐后缀名都可自定义。
 * 文件名/标题/URL 命中关键词，或以任意自定义后缀结尾，即进入音乐播放器（不区分大小写）。
 */
public final class MusicDetectSetting {

    private static final String KEY_KEYWORDS = "music_detect_keywords";
    private static final String KEY_EXTENSIONS = "music_detect_extensions";
    /** 默认关键词：[听]、音乐（逗号分隔） */
    private static final String DEFAULT_KEYWORDS = "[听],音乐";
    /** 默认音乐后缀（逗号分隔，不固定，用户可改） */
    private static final String DEFAULT_EXTENSIONS = ".mp3,.flac,.wav,.ape,.m4a,.aac,.ogg,.oga,.opus,.wma,.aiff,.aif,.mid,.midi,.dsf,.dff";

    private MusicDetectSetting() {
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

    /** 获取自定义音乐后缀串（逗号/空格分隔），未设置时返回默认值 */
    public static String getExtensions() {
        String v = Prefers.getString(KEY_EXTENSIONS);
        return v == null || v.isEmpty() ? DEFAULT_EXTENSIONS : v;
    }

    public static void putExtensions(String extensions) {
        Prefers.put(KEY_EXTENSIONS, extensions == null ? "" : extensions.trim());
    }

    public static String getDefaultExtensions() {
        return DEFAULT_EXTENSIONS;
    }

    /** 重置：关键词 + 后缀都恢复默认 */
    public static void reset() {
        Prefers.put(KEY_KEYWORDS, DEFAULT_KEYWORDS);
        Prefers.put(KEY_EXTENSIONS, DEFAULT_EXTENSIONS);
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

    /** 名称是否以任意自定义音乐后缀结尾（去掉 ?query/#fragment 后判断，不区分大小写）。 */
    public static boolean matchesExtension(String value) {
        if (value == null || value.isEmpty()) return false;
        String token = value.toLowerCase();
        int q = token.indexOf('?'), f = token.indexOf('#'), end = token.length();
        if (q >= 0) end = Math.min(end, q);
        if (f >= 0) end = Math.min(end, f);
        token = token.substring(0, end);
        String[] exts = getExtensions().toLowerCase().split("[,，\\s;；]+");
        for (String e : exts) {
            if (e.isEmpty()) continue;
            if (!e.startsWith(".")) e = "." + e;
            if (token.endsWith(e)) return true;
        }
        return false;
    }
}