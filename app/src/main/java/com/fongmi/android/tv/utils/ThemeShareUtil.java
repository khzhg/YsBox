package com.fongmi.android.tv.utils;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.widget.Toast;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.setting.Setting;

import java.util.Locale;

/**
 * 弹窗/胶囊配色导入导出：把所有颜色与风格档序列化成一段可分享的配色码。
 * 格式：FMTHEME1|<dialogStyle>|<chipStyle>|<10 个颜色十六进制>
 * 颜色顺序：dialogBorder, dialogBg, dialogText, dialogAccent, chipBg, chipText
 * （-1 表示未设置）。导出直接复制到剪贴板，导入从剪贴板或粘贴框读取。
 */
public final class ThemeShareUtil {

    private static final String PREFIX = "FMTHEME1|";

    private ThemeShareUtil() {
    }

    /** 导出当前配色为配色码 */
    public static String exportCode() {
        return String.format(Locale.US, "%s%d|%d|%d|%d|%d|%d|%d|%d",
                PREFIX,
                Setting.getDialogStyle(),
                Setting.getChipStyle(),
                Setting.getDialogCustomBorder(),
                Setting.getDialogCustomBg(),
                Setting.getDialogCustomText(),
                Setting.getDialogCustomAccent(),
                Setting.getChipCustomBg(),
                Setting.getChipCustomText());
    }

    /** 把当前配色复制到剪贴板 */
    public static void copyToClipboard(Context ctx) {
        String code = exportCode();
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("theme", code));
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        Toast.makeText(ctx, R.string.theme_export_done, Toast.LENGTH_SHORT).show();
    }

    /** 解析并应用配色码，成功返回 true */
    public static boolean importCode(String raw) {
        if (raw == null) return false;
        String code = raw.trim();
        if (!code.startsWith(PREFIX)) return false;
        String[] p = code.substring(PREFIX.length()).split("\\|");
        if (p.length < 8) return false;
        try {
            int dialogStyle = Integer.parseInt(p[0]);
            int chipStyle = Integer.parseInt(p[1]);
            int border = Integer.parseInt(p[2]);
            int bg = Integer.parseInt(p[3]);
            int text = Integer.parseInt(p[4]);
            int accent = Integer.parseInt(p[5]);
            int chipBg = Integer.parseInt(p[6]);
            int chipText = Integer.parseInt(p[7]);
            // 校验风格档合法
            if (dialogStyle < com.fongmi.android.tv.ui.dialog.DialogThemeHelper.STYLE_CUSTOM || dialogStyle > com.fongmi.android.tv.ui.dialog.DialogThemeHelper.STYLE_COUNT - 1) return false;
            Setting.putDialogStyle(dialogStyle);
            Setting.putChipStyle(chipStyle);
            Setting.putDialogCustomBorder(border);
            Setting.putDialogCustomBg(bg);
            Setting.putDialogCustomText(text);
            Setting.putDialogCustomAccent(accent);
            Setting.putChipCustomBg(chipBg);
            Setting.putChipCustomText(chipText);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}