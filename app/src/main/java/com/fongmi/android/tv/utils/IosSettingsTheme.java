package com.fongmi.android.tv.utils;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

/**
 * iOS 风格设置页的「胶囊背景」跟随器。
 *
 * <p>设置页卡片不再写死深色：跟随「胶囊背景」三档（ChipThemeHelper.getStyle()）：
 * <ul>
 * <li>白色磨砂玻璃 → 白卡 + 深字（iOS Light）</li>
 * <li>半透明深灰黑 → 深灰卡 + 白字（iOS Dark）</li>
 * <li>跟随弹窗风格 → 由弹窗明暗自动决定，与 ChipThemeHelper 同口径</li>
 * </ul>
 * 与 ChipThemeHelper.cardColor()/cardStroke() 同源，保证「胶囊背景」设置同时
 * 控制详情卡、功能胶囊、底栏胶囊与设置页卡片。</p>
 *
 * <p>XML 打 tag 标记（ios_card / ios_row / ios_separator / ios_chevron /
 * ios_label / ios_value / ios_tertiary / ios_tint_text / ios_destructive_text…），
 * 本类在 onViewCreated 后统一遍历上色；找不到 tag 体系的页面零影响。</p>
 */
public final class IosSettingsTheme {

    /** tag 常量（与 XML android:tag 对应）。chip_row_ios 前缀由 ChipThemeHelper 做直角背景，
     *  这里只负责文字色调（tint/destructive 变体），不再碰行背景。 */
    public static final String TAG_CARD = "ios_card";
    public static final String TAG_ROW_TINT = "chip_row_ios_tint";
    public static final String TAG_ROW_DESTRUCTIVE = "chip_row_ios_destructive";
    public static final String TAG_SEPARATOR = "ios_separator";
    public static final String TAG_CHEVRON = "ios_chevron";
    public static final String TAG_LABEL = "ios_label";
    public static final String TAG_VALUE = "ios_value";
    public static final String TAG_TERTIARY = "ios_tertiary";
    public static final String TAG_TINT_TEXT = "ios_tint_text";
    /** 分组标题（站点与内容 / 网络与存储 …）：跟随主题强调色 */
    public static final String TAG_SECTION = "ios_section";
    public static final String TAG_DESTRUCTIVE_TEXT = "ios_destructive_text";

    // 深色档配色（半透明深灰黑 + 白字）
    private static final int DARK_CARD = 0xE61C1C22;
    private static final int DARK_CARD_PRESSED = 0xF03A3A44;
    private static final int DARK_SEPARATOR = 0x26FFFFFF;
    private static final int DARK_LABEL = 0xFFFFFFFF;
    private static final int DARK_VALUE = 0xB3EBEBF5;
    private static final int DARK_TERTIARY = 0x66EBEBF5;
    private static final int DARK_CHEVRON = 0x66EBEBF5;
    // 浅色档配色（白色磨砂 + 深字，iOS Light）
    private static final int LIGHT_CARD = 0xE6F7F7FA;
    private static final int LIGHT_CARD_PRESSED = 0xF0FFFFFF;
    private static final int LIGHT_SEPARATOR = 0x263C3C43;
    private static final int LIGHT_LABEL = 0xFF1C1C1E;
    private static final int LIGHT_VALUE = 0xB33C3C43;
    private static final int LIGHT_TERTIARY = 0x663C3C43;
    private static final int LIGHT_CHEVRON = 0x663C3C43;
    // 强调色（深底用更亮的蓝，浅底用 iOS 标准蓝）
    private static final int DARK_TINT = 0xFF4E9FFF;
    private static final int LIGHT_TINT = 0xFF0A84FF;
    private static final int DESTRUCTIVE = 0xFFFF5147;

    private IosSettingsTheme() {
    }

    /** 设置页分组卡片底色：按胶囊背景 7 档取色。
     *  原 3 档保持既有视觉，新增 4 档补上对应卡片色，避免选了「蓝色玻璃」卡片仍是黑的。 */
    public static int groupCardColor() { return cardBgForStyle(); }

    private static int cardBgForStyle() {
        int style = com.fongmi.android.tv.ui.dialog.ChipThemeHelper.getStyle();
        switch (style) {
            case com.fongmi.android.tv.ui.dialog.ChipThemeHelper.STYLE_SOLID_DARK: return 0xFF2A2E37;
            case com.fongmi.android.tv.ui.dialog.ChipThemeHelper.STYLE_SOLID_WHITE: return 0xFFFFFFFF;
            case com.fongmi.android.tv.ui.dialog.ChipThemeHelper.STYLE_BLUE_GLASS: return 0xFF24529C;
            case com.fongmi.android.tv.ui.dialog.ChipThemeHelper.STYLE_MINIMAL: return 0xE61C1C22;
            case com.fongmi.android.tv.ui.dialog.ChipThemeHelper.STYLE_CUSTOM: {
                int c = com.fongmi.android.tv.setting.Setting.getChipCustomBg();
                return c == -1 ? 0xFF2A2E37 : c;
            }
            case com.fongmi.android.tv.ui.dialog.ChipThemeHelper.STYLE_GLASS: return LIGHT_CARD;
            case com.fongmi.android.tv.ui.dialog.ChipThemeHelper.STYLE_DARK: return DARK_CARD;
            case com.fongmi.android.tv.ui.dialog.ChipThemeHelper.STYLE_FOLLOW:
            default: return isLight() ? LIGHT_CARD : DARK_CARD;
        }
    }

    /** 是否浅色胶囊背景档（与 ChipThemeHelper 全档位同口径，复用 isChipLight） */
    private static boolean isLight() {
        return com.fongmi.android.tv.ui.dialog.ChipThemeHelper.isChipLight();
    }

    /** 文字色解析：自定义档所有文字统一用用户选的纯色（不衰减透明度，所见即所得）；
     *  非自定义档才用深浅配色的透明度层次。 */
    private static int txt(int fallback, float alphaMul) {
        if (com.fongmi.android.tv.ui.dialog.ChipThemeHelper.getStyle()
                == com.fongmi.android.tv.ui.dialog.ChipThemeHelper.STYLE_CUSTOM) {
            return com.fongmi.android.tv.ui.dialog.ChipThemeHelper.customTextOr(fallback, 1f);
        }
        return fallback;
    }

    /** 入口：遍历上色。仅在含 tag 标记的根视图上生效。 */
    public static void apply(View root) {
        if (root == null) return;
        if (!hasTags(root)) return;
        boolean light = isLight();
        paint(root, light);
    }

    private static boolean hasTags(View v) {
        Object tag = v.getTag();
        if (tag instanceof String) {
            String t = (String) tag;
            if (t.startsWith("ios_") || t.startsWith("chip_row_ios")) return true;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) if (hasTags(g.getChildAt(i))) return true;
        }
        return false;
    }

    private static void paint(View v, boolean light) {
        Object tag = v.getTag();
        if (tag instanceof String) applyTag(v, (String) tag, light);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) paint(g.getChildAt(i), light);
        }
    }

    private static void applyTag(View v, String tag, boolean light) {
        int density = Math.max(1, Math.round(v.getResources().getDisplayMetrics().density));
        switch (tag) {
            case TAG_CARD:
                setCardBg(v, light, false, density);
                break;
            case TAG_ROW_TINT:
                if (v instanceof TextView) ((TextView) v).setTextColor(light ? LIGHT_TINT : DARK_TINT);
                break;
            case TAG_ROW_DESTRUCTIVE:
                if (v instanceof TextView) ((TextView) v).setTextColor(DESTRUCTIVE);
                break;
            case TAG_SEPARATOR:
                v.setBackgroundColor(light ? LIGHT_SEPARATOR : DARK_SEPARATOR);
                break;
            case TAG_CHEVRON:
                if (v instanceof ImageView) ((ImageView) v).setColorFilter(light ? LIGHT_CHEVRON : DARK_CHEVRON);
                break;
            case TAG_LABEL:
                if (v instanceof TextView) ((TextView) v).setTextColor(txt(light ? LIGHT_LABEL : DARK_LABEL, 1f));
                break;
            case TAG_VALUE:
                if (v instanceof TextView) ((TextView) v).setTextColor(txt(light ? LIGHT_VALUE : DARK_VALUE, 0.7f));
                break;
            case TAG_SECTION:
                if (v instanceof TextView) {
                    // 分组标题跟随「主界面主题色」，颜色解析统一交给 GroupHeaderUtil，
                    // 保证设置页(ios_section)与增强功能等页(group_header)的取色逻辑完全一致。
                    int accent = GroupHeaderUtil.themeColor(v.getContext());
                    ((TextView) v).setTextColor(accent != 0 ? accent : txt(light ? LIGHT_VALUE : DARK_VALUE, 0.7f));
                }
                break;
            case TAG_TERTIARY:
                if (v instanceof TextView) ((TextView) v).setTextColor(txt(light ? LIGHT_TERTIARY : DARK_TERTIARY, 0.45f));
                break;
            case TAG_TINT_TEXT:
                if (v instanceof TextView) ((TextView) v).setTextColor(light ? LIGHT_TINT : DARK_TINT);
                break;
            case TAG_DESTRUCTIVE_TEXT:
                if (v instanceof TextView) ((TextView) v).setTextColor(DESTRUCTIVE);
                break;
        }
    }

    /** 背景上色：外层分组卡 14dp 圆角（行背景由 ChipThemeHelper 直角处理，不在此） */
    private static void setCardBg(View v, boolean light, boolean pressed, int density) {
        int normal = cardBgForStyle();
        int pressedColor = light ? LIGHT_CARD_PRESSED : DARK_CARD_PRESSED;
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(14f * density);
        bg.setColor(pressed ? pressedColor : normal);
        if (pressed) {
            v.setBackground(new RippleDrawable(ColorStateList.valueOf(light ? 0x143C3C43 : 0x22FFFFFF), bg, null));
        } else {
            v.setBackground(bg);
        }
    }
}
