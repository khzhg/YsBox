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

    /**
     * 让 EditText 光标颜色跟随胶囊文字色：浅色胶囊=深光标，深色胶囊=白光标。
     * XML 里 textCursorDrawable 写死白色，浅底时看不见，故用代码动态染色。
     * API 29+ 有 setCursorColor；低版本反射 mCursorDrawable 后 setTintList。
     */
    public static void applyCursor(android.widget.EditText edit) {
        if (edit == null) return;
        int color = inputText(edit.getContext());
        // 直接替换为带颜色的 cursor drawable，避免依赖 @hide 的 setCursorColor / mCursorDrawable
        try {
            GradientDrawable cursor = new GradientDrawable();
            cursor.setShape(GradientDrawable.RECTANGLE);
            cursor.setColor(color);
            int w = dp(edit.getContext(), 2);
            // 高度随文字大小，避免过短看不见
            int h = Math.max(dp(edit.getContext(), 18), (int) edit.getTextSize());
            cursor.setSize(w, h);
            edit.setTextCursorDrawable(cursor);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }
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
    /** 输入框文字色：按实际输入框背景亮度取反，避免白底白字/黑底黑字。 */
    public static int inputText(Context c) { return isLightColor(bg(c)) ? 0xFF1C1C1E : 0xFFFFFFFF; }
    /** 输入框提示词色：同样按实际输入框背景亮度取反，再降低不透明度。 */
    public static int inputTextDim(Context c) { return isLightColor(bg(c)) ? 0x991C1C1E : 0xB3EBEBF5; }
    /** 判断颜色是否偏亮（与 onAccent 相同的亮度公式）。 */
    private static boolean isLightColor(int color) {
        double lum = 0.299 * android.graphics.Color.red(color)
                + 0.587 * android.graphics.Color.green(color)
                + 0.114 * android.graphics.Color.blue(color);
        return lum > 160;
    }
    /** 选中态强调色：设计档用各自配色；其余档统一用弹窗强调色（与 ChipThemeHelper.apply 的选中描边一致） */
    public static int accent(Context c) {
        int style = ChipThemeHelper.getStyle();
        if (ChipThemeHelper.isDesignStyle(style)) return ChipThemeHelper.designAccent(c, style);
        return DialogThemeHelper.accent(c);
    }
    /** 选中态背景色：与 ChipThemeHelper.apply 的选中态一致，随胶囊档位变化 */
    public static int selectedBg(Context c) {
        int style = ChipThemeHelper.getStyle();
        int selCustom = ChipThemeHelper.customSelectedBg(style);
        if (selCustom != -1) return selCustom;
        if (ChipThemeHelper.isDesignStyle(style)) {
            // 设计档：各档自己的选中底色（渐变档取起始色）
            switch (style) {
                case ChipThemeHelper.STYLE_DEEP: return 0xFF2A3B52;
                case ChipThemeHelper.STYLE_FROST: return 0xFF8A7D68;
                case ChipThemeHelper.STYLE_GRADIENT: return 0xFF7E6BA8;
                case ChipThemeHelper.STYLE_AURORA: return 0xFF2979FF;
            }
        }
        boolean light = light();
        // 与 ChipThemeHelper.apply 一致：浅色档用玻璃选中底；
        // 深色非设计档（含深灰磨砂）用实心强调色，
        // 避免选中/未选中都是深灰而看不出区别。
        return light ? 0xB3FFFFFF : DialogThemeHelper.accent(c);
    }
    /** 选中态文字：基于选中背景实际亮度取深字/白字，保证任何档位都清晰 */
    public static int onAccent(Context c) {
        int bg = selectedBg(c);
        double lum = 0.299 * android.graphics.Color.red(bg)
                + 0.587 * android.graphics.Color.green(bg)
                + 0.114 * android.graphics.Color.blue(bg);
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
    /** 选中态胶囊：背景色随胶囊档位变化（复用 ChipThemeHelper 的选中逻辑） */
    public static Drawable accentPill(Context c, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(dp(c, radiusDp));
        d.setColor(selectedBg(c));
        d.setStroke(dp(c, 1), accent(c));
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
        // TextInputLayout：Material 的输入框靠 box 画背景，必须显式设为填充模式才看得到胶囊，
        // 否则输入区完全透明（“上部分为什么没有胶囊”）。圆角/底色/描边/提示词全部跟随胶囊档位。
        if (v instanceof com.google.android.material.textfield.TextInputLayout) {
            com.google.android.material.textfield.TextInputLayout til =
                    (com.google.android.material.textfield.TextInputLayout) v;
            android.content.Context c = v.getContext();
            int r = dp(c, 14);
            til.setBoxBackgroundMode(com.google.android.material.textfield.TextInputLayout.BOX_BACKGROUND_FILLED);
            til.setBoxBackgroundColor(bg(c));
            til.setBoxStrokeColor(stroke(c));
            til.setBoxStrokeWidth(0);
            til.setBoxStrokeWidthFocused(0);
            til.setBoxCornerRadii(r, r, r, r);
            til.setHintTextColor(ColorStateList.valueOf(inputTextDim(c)));
            android.widget.EditText inner = til.getEditText();
            if (inner != null) {
                inner.setBackground(null);   // 底色由 TextInputLayout 统一画，避免双层
                inner.setTextColor(inputText(c));
                inner.setHintTextColor(inputTextDim(c));
            }
        }
        // 分组行(chip_row)：背景与圆角完全交给 ChipThemeHelper.applyRows 处理
        // （首行上圆、末行下圆、中间直角，整体外框一个圆弧），这里只补文字色，不抢背景。
        if (v instanceof android.widget.TextView && row) {
            android.widget.TextView tv = (android.widget.TextView) v;
            tv.setTextColor(text(v.getContext()));
            // 输入框还要改提示词色：XML 里常写死 @color/white_40，在浅色胶囊上会看不见
            if (tv instanceof android.widget.EditText) {
                tv.setHintTextColor(inputTextDim(v.getContext()));
            }
        }
        if (v instanceof android.widget.EditText && !row) {
            // 没打 chip_row 的独立输入框：本身是独立控件，给圆角胶囊 + 文字色
            v.setBackground(pill(v.getContext(), 16));
            ((android.widget.EditText) v).setTextColor(inputText(v.getContext()));
            ((android.widget.EditText) v).setHintTextColor(inputTextDim(v.getContext()));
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