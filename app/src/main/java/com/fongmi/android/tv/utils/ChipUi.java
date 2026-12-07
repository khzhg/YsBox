package com.fongmi.android.tv.utils;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.TextView;
import com.fongmi.android.tv.ui.dialog.ChipThemeHelper;
import com.fongmi.android.tv.ui.dialog.DialogThemeHelper;
/** 统一控件着色：所有胶囊/卡片/按钮都从这里取色，保证跟随「胶囊背景」设置实时生效。 */
public final class ChipUi {
    private ChipUi() {}
    private static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
    /** 通用胶囊背景（跟随胶囊背景档位），radius 为 dp */
    public static Drawable pill(Context c, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(dp(c, radiusDp));
        d.setColor(ChipThemeHelper.cardColor(c));
        d.setStroke(dp(c, 1), ChipThemeHelper.cardStroke(c));
        return new RippleDrawable(ColorStateList.valueOf(0x22FFFFFF), d, null);
    }
    /** 强调色实心胶囊（选中态/下载按钮） */
    public static Drawable accentPill(Context c, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(dp(c, radiusDp));
        d.setColor(DialogThemeHelper.accent(c));
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), d, null);
    }
    /** 卡片背景（跟随胶囊背景档位） */
    public static Drawable card(Context c, float radiusDp) {
        return pill(c, radiusDp);
    }
    /** 文字色：浅底深字 / 深底白字 */
    public static int text(Context c) {
        return ChipThemeHelper.textNormal(c);
    }
    /** 次要文字色 */
    public static int textDim(Context c) {
        boolean light = DialogThemeHelper.isLightSurface(c);
        return light ? 0x991C1C1E : 0xB3EBEBF5;
    }
    /** 给一个 View 套用跟随主题的胶囊背景 */
    public static void applyPill(View v, float radiusDp) { v.setBackground(pill(v.getContext(), radiusDp)); }
    /** 给 TextView 套用跟随主题的胶囊 + 主文字色 */
    public static void applyPillText(TextView v, float radiusDp) {
        applyPill(v, radiusDp);
        v.setTextColor(text(v.getContext()));
    }
}