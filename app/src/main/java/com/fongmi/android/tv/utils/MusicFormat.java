package com.fongmi.android.tv.utils;

import android.net.Uri;
import java.util.Locale;

/** 音乐格式识别：文件扩展名 + MIME 双口径。命中即路由到音乐播放器。 */
public final class MusicFormat {

    private MusicFormat() {
    }

    /** URL / 路径 / 文件名是否是音乐格式（自定义后缀 + 自定义关键词） */
    public static boolean isMusic(String value) {
        if (value == null) return false;
        // 自定义后缀判断（后缀不固定，用户可在设置页编辑）
        if (MusicDetectSetting.matchesExtension(value)) return true;
        // 自定义关键词判断：文件名/标题含关键词（如 [听]、音乐）也算音乐
        if (matchesKeyword(value)) return true;
        return false;
    }

    /** 是否命中自定义音乐识别关键词（不区分大小写，逗号/空格/分号分隔）。 */
    public static boolean matchesKeyword(String value) {
        if (value == null || value.isEmpty()) return false;
        String rules = MusicDetectSetting.getKeywords();
        if (rules == null || rules.trim().isEmpty()) return false;
        String v = value.toLowerCase(Locale.US);
        for (String rule : rules.split("[,\\s;；，]+")) {
            if (rule.isEmpty()) continue;
            if (v.contains(rule.toLowerCase(Locale.US))) return true;
        }
        return false;
    }

    /** Uri 是否是音乐（按路径判断；content:// 的扩展名通常在路径尾部） */
    public static boolean isMusic(Uri uri) {
        return uri != null && isMusic(uri.toString());
    }
}