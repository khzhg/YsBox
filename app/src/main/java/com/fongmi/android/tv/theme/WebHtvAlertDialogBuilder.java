package com.fongmi.android.tv.theme;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Window;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.EditText;
import android.os.Build;

import androidx.annotation.NonNull;

import com.fongmi.android.tv.ui.dialog.ChipThemeHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * 实验室移植兼容类：webhtv 的弹窗构建入口。
 * 在 webhtv 中它额外做了 ThemeController 主题绑定；
 * zhxy 无该主题系统，这里改为：弹窗背景跟随胶囊配色（背景色+描边），
 * 保留原构造签名以兼容 lab 代码调用。
 */
public class WebHtvAlertDialogBuilder extends MaterialAlertDialogBuilder {

    public WebHtvAlertDialogBuilder(Context context) {
        super(context);
    }

    public WebHtvAlertDialogBuilder(Context context, int themeResId) {
        super(context, themeResId);
    }

    @NonNull
    @Override
    public androidx.appcompat.app.AlertDialog create() {
        androidx.appcompat.app.AlertDialog dialog = super.create();
        Context ctx = getContext();
        Window window = dialog.getWindow();
        if (window != null && ctx != null) {
            // 背景 = 胶囊背景色，圆角 + 胶囊描边，跟随当前胶囊档位
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.RECTANGLE);
            bg.setCornerRadius(16 * ctx.getResources().getDisplayMetrics().density);
            bg.setColor(ChipThemeHelper.cardColor(ctx));
            int stroke = ChipThemeHelper.cardStroke(ctx);
            bg.setStroke(Math.max(1, Math.round(ctx.getResources().getDisplayMetrics().density)), stroke);
            window.setBackgroundDrawable(bg);
        }
        // 文字色必须跟随弹窗背景明暗：浅底深字 / 深底白字，
        // 否则白色胶囊档会变成「白底 + 主题浅紫字」，几乎看不清。
        // 注意：不能只在这里 setOnShowListener —— 多处调用方会再 setOnShowListener 覆盖掉它，
        // 造成「胶囊浅底 + 白字标题」看不清。这里先挂一次，并暴露 applyTextColors 供调用方在
        // 自己的 onShowListener 里合并调用；show() 后也会再兜底刷一次。
        applyTextColors(dialog, ctx);
        dialog.setOnShowListener(d -> applyTextColors((androidx.appcompat.app.AlertDialog) d, ctx));
        return dialog;
    }

    /** 让标题/正文/按钮文字色跟随胶囊背景明暗（浅底深字 / 深底白字）。可在自定义 onShowListener 中调用。 */
    public static void applyTextColors(androidx.appcompat.app.AlertDialog dialog, Context ctx) {
        if (dialog == null || ctx == null) return;
        final boolean light = isLight(ChipThemeHelper.cardColor(ctx));
        final int primary = light ? 0xFF1A1C1E : 0xFFFFFFFF;
        final int secondary = light ? 0xFF3A3D44 : 0xFFD5D8E0;
        final int btnColor = light ? 0xFF2E5A88 : 0xFF8AB4F8;
        int titleId = ctx.getResources().getIdentifier("alertTitle", "id", "android");
        if (titleId == 0) titleId = ctx.getResources().getIdentifier("alertTitle", "id", ctx.getPackageName());
        TextView title = titleId == 0 ? null : dialog.findViewById(titleId);
        if (title != null) title.setTextColor(primary);
        TextView msg = dialog.findViewById(android.R.id.message);
        if (msg != null) msg.setTextColor(secondary);
        tintButton(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE), btnColor);
        tintButton(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE), secondary);
        tintButton(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEUTRAL), secondary);
        // setView 注入的自定义布局：文字色也要跟随胶囊明暗，避免「白字 + 浅色胶囊」。
        View custom = dialog.findViewById(android.R.id.custom);
        applyViewTextColors(custom, light, primary, secondary);
        // ★ 兜底：Material3 Dark 父主题下标题 id 常不是 alertTitle，findViewById 取不到，
        //   标题会保留深色主题的白字，在浅色胶囊底上几乎看不见。
        //   这里遍历整个 window 装饰视图，把仍是「主题白字」的 TextView 按明暗改写。
        //   注意只改「默认白/黑」的纯色文字，不碰已显式设过色的控件。
        View decor = dialog.getWindow() == null ? null : dialog.getWindow().getDecorView();
        if (decor != null) forceTextColor(decor, primary, light);
    }

    /**
     * 兜底改写：浅底时把「近乎纯白」的文字改成深色；深底时把「近乎纯黑」的文字改成白色。
     * 只改默认主题色，已显式设过彩色/灰阶的控件（如状态绿/错误红）保持不变——
     * 判定阈值：浅底时 textColor 亮度 > 0xE0 才改；深底时亮度 < 0x20 才改。
     */
    private static void forceTextColor(View v, int target, boolean light) {
        if (v == null) return;
        if (v instanceof android.widget.EditText) {
            android.widget.EditText e = (android.widget.EditText) v;
            ColorStateList cs = e.getTextColors();
            int cur = cs == null ? 0 : cs.getDefaultColor();
            if (needsFix(cur, light)) e.setTextColor(target);
            ColorStateList hc = e.getHintTextColors();
            if (hc != null && needsFix(hc.getDefaultColor(), light))
                e.setHintTextColor(light ? 0xFF3A3D44 : 0xFFD5D8E0);
        } else if (v instanceof TextView) {
            TextView t = (TextView) v;
            if (t instanceof Button) return; // 按钮已单独 tint
            ColorStateList cs = t.getTextColors();
            int cur = cs == null ? 0 : cs.getDefaultColor();
            if (needsFix(cur, light)) t.setTextColor(target);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) forceTextColor(g.getChildAt(i), target, light);
        }
    }

    /** 该颜色是否是「默认白字（浅底时需改深）」或「默认黑字（深底时需改白）」。 */
    private static boolean needsFix(int c, boolean light) {
        if (Color.alpha(c) < 0x10) return false;
        double lum = 0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c);
        return light ? lum > 0xE0 : lum < 0x20;
    }

    /** 递归给内容区 TextView/EditText 上色；跳过 Switch/Button 等自带控件。 */
    private static void applyViewTextColors(View v, boolean light, int primary, int secondary) {
        if (v == null) return;
        if (v instanceof EditText) {
            ((EditText) v).setTextColor(primary);
            ((EditText) v).setHintTextColor(secondary);
        } else if (v instanceof TextView) {
            ((TextView) v).setTextColor(primary);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) applyViewTextColors(g.getChildAt(i), light, primary, secondary);
        }
    }

    private static void tintButton(Button b, int color) {
        if (b != null) b.setTextColor(color);
    }
    /** 合成到白底后的亮度判断（背景可能半透明）。 */
    private static boolean isLight(int c) {
        int a = Color.alpha(c);
        if (a < 255) {
            float t = a / 255f;
            int r = Math.round(Color.red(c) * t + 255 * (1 - t));
            int g = Math.round(Color.green(c) * t + 255 * (1 - t));
            int bl = Math.round(Color.blue(c) * t + 255 * (1 - t));
            c = Color.rgb(r, g, bl);
        }
        double lum = 0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c);
        return lum > 150;
    }
}
