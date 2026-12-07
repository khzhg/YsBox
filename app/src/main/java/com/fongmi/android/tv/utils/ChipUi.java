package com.fongmi.android.tv.utils;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.widget.TextView;
import com.fongmi.android.tv.ui.dialog.ChipThemeHelper;
import com.fongmi.android.tv.ui.dialog.DialogThemeHelper;
/** 统一控件着色：所有胶囊/卡片/按钮统一按「胶囊背景」档位取色，明暗只用 isChipLight 一个口径。 */
public final class ChipUi {
    private ChipUi() {}
    private static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
    /** 是否浅色胶囊（唯一明暗口径：直接看用户选的胶囊档位） */
    public static boolean light() { return ChipThemeHelper.isChipLight(); }
    /** 胶囊/卡片底色（跟随用户设置的胶囊档位） */
    public static int bg(Context c) { return ChipThemeHelper.cardColor(c); }
    /** 胶囊描边 */
    public static int stroke(Context c) { return ChipThemeHelper.cardStroke(c); }
    /** 主文字色：浅胶囊深字 / 深胶囊白字，且与 cardColor 严格同源 */
    public static int text(Context c) { return light() ? 0xFF1C1C1E : 0xFFFFFFFF; }
    /** 次要文字色 */
    public static int textDim(Context c) { return light() ? 0x991C1C1E : 0xB3EBEBF5; }
    /** 选中态强调色：优先胶囊档位自己的强调色，跟随档用弹窗强调色 */
    public static int accent(Context c) {
        int style = ChipThemeHelper.getStyle();
        if (ChipThemeHelper.isDesignStyle(style)) return ChipThemeHelper.designAccent(c, style);
        return DialogThemeHelper.accent(c);
    }
    /** 选中态文字：按强调色明暗自动取白/黑 */
    public static int onAccent(Context c) {
        int color = accent(c);
        double lum = 0.299 * android.graphics.Color.red(color)
                + 0.587 * android.graphics.Color.green(color)
                + 0.114 * android.graphics.Color.blue(color);
        return lum > 160 ? 0xFF1C1C1E : 0xFFFFFFFF;
    }
    /** 通用圆角背景（跟随胶囊档位） */
    public static Drawable pill(Context c, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(dp(c, radiusDp));
        d.setColor(bg(c));
        d.setStroke(dp(c, 1), stroke(c));
        return new RippleDrawable(ColorStateList.valueOf(0x22FFFFFF), d, null);
    }
    /** 强调色实心胶囊（选中态） */
    public static Drawable accentPill(Context c, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(dp(c, radiusDp));
        d.setColor(accent(c));
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), d, null);
    }
    public static Drawable card(Context c, float radiusDp) { return pill(c, radiusDp); }
    public static void applyPill(View v, float radiusDp) { v.setBackground(pill(v.getContext(), radiusDp)); }
    public static void applyPillText(TextView v, float radiusDp) {
        applyPill(v, radiusDp);
        v.setTextColor(text(v.getContext()));
    }
    /** 递归统一表单：所有带 chip_row / shape_item 的输入框、行、按钮一律动态着色。 */
    public static void applyForm(android.view.View root) {
        if (root == null) return;
        walk(root);
    }
    private static void walk(View v) {
        Object tag = v.getTag();
        String t = tag instanceof String ? (String) tag : "";
        boolean row = "chip_row".equals(t) || t.startsWith("chip_row_ios");
        // 带 chip_row tag 的容器/输入框：动态胶囊背景 + 圆角
        if (row) v.setBackground(pill(v.getContext(), 16));
        if (v instanceof android.widget.EditText && !row) {
            // 没打 tag 的输入框也统一圆角胶囊
            v.setBackground(pill(v.getContext(), 16));
            ((android.widget.EditText) v).setTextColor(text(v.getContext()));
            ((android.widget.EditText) v).setHintTextColor(textDim(v.getContext()));
        }
        if (v instanceof android.widget.TextView && row) {
            // 行内文字按主题色（hint/占位保持次要色）
            ((android.widget.TextView) v).setTextColor(text(v.getContext()));
        }
        if (v instanceof com.google.android.material.button.MaterialButton) {
            com.google.android.material.button.MaterialButton b =
                    (com.google.android.material.button.MaterialButton) v;
            b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(bg(v.getContext())));
            b.setTextColor(text(v.getContext()));
            b.setCornerRadius(dp(v.getContext(), 16));
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) walk(g.getChildAt(i));
        }
    }
}