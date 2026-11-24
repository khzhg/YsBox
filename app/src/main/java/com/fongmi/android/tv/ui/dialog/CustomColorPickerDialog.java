package com.fongmi.android.tv.ui.dialog;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.fongmi.android.tv.R;

import java.util.function.IntConsumer;

/**
 * 自定义颜色调色盘：HSV 四滑杆（色相/饱和度/明度/透明度）+ 实时预览 + 16 个预设色块。
 * 供胶囊背景/文字色自定义使用。关闭弹窗即回调最终颜色。
 */
public final class CustomColorPickerDialog {

    private static final int TAG_ROW = 0x7F010101; // 自定义 tag key：存滑杆所在行容器

    private static final int[] PRESETS = {
            0xFF000000, 0xFFFFFFFF, 0xFF1C1C1E, 0xFF8A8A8A,
            0xFFFF5252, 0xFFFF8800, 0xFFFFD600, 0xFF4CAF50,
            0xFF00BCD4, 0xFF4A9EFF, 0xFF6750A4, 0xFFE91E63,
            0xFF2A2E37, 0xFF424242, 0xFF00ACC1, 0xFF795548
    };

    private CustomColorPickerDialog() {
    }

    /**
     * @param activity  宿主
     * @param title     标题
     * @param current   当前颜色（ARGB）
     * @param onPick    选色回调
     */
    public static void show(Activity activity, String title, int current, IntConsumer onPick) {
        int pad = dp(activity, 20);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(activity, 12), pad, dp(activity, 8));

        float[] hsv = new float[3];
        Color.colorToHSV(current, hsv);
        int alpha = Color.alpha(current);
        final int[] result = {current};

        // 预览色块
        View preview = new View(activity);
        GradientDrawable pd = new GradientDrawable();
        pd.setCornerRadius(dp(activity, 12));
        pd.setColor(current);
        pd.setStroke(dp(activity, 1), 0x33000000);
        preview.setBackground(pd);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(activity, 56));
        pp.setMargins(0, 0, 0, dp(activity, 16));
        preview.setLayoutParams(pp);
        root.addView(preview);

        final TextView valueText = new TextView(activity);
        valueText.setTextColor(DialogThemeHelper.primaryText(activity));
        valueText.setTextSize(13);
        valueText.setGravity(Gravity.CENTER);
        valueText.setPadding(0, 0, 0, dp(activity, 12));
        root.addView(valueText);

        // 四个滑杆：色相 0-360、饱和度/明度/透明度 0-100
        SeekBar hue = seek(activity, "色相", (int) hsv[0], 360);
        SeekBar sat = seek(activity, "饱和度", Math.round(hsv[1] * 100), 100);
        SeekBar val = seek(activity, "明度", Math.round(hsv[2] * 100), 100);
        SeekBar alp = seek(activity, "透明度", alpha * 100 / 255, 100);
        root.addView((View) hue.getTag(TAG_ROW));
        root.addView((View) sat.getTag(TAG_ROW));
        root.addView((View) val.getTag(TAG_ROW));
        root.addView((View) alp.getTag(TAG_ROW));

        final boolean[] updating = {false};
        SeekBar.OnSeekBarChangeListener listener = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (updating[0]) return;
                hsv[0] = hue.getProgress();
                hsv[1] = sat.getProgress() / 100f;
                hsv[2] = val.getProgress() / 100f;
                int a = Math.round(alp.getProgress() * 255f / 100f);
                int rgb = Color.HSVToColor(hsv);
                result[0] = Color.argb(a, Color.red(rgb), Color.green(rgb), Color.blue(rgb));
                pd.setColor(result[0]);
                valueText.setText(String.format("#%08X", result[0]));
            }
        };
        hue.setOnSeekBarChangeListener(listener);
        sat.setOnSeekBarChangeListener(listener);
        val.setOnSeekBarChangeListener(listener);
        alp.setOnSeekBarChangeListener(listener);
        valueText.setText(String.format("#%08X", current));

        // 预设色块
        TextView presetLabel = new TextView(activity);
        presetLabel.setText("预设颜色");
        presetLabel.setTextColor(DialogThemeHelper.secondaryText(activity));
        presetLabel.setTextSize(12);
        presetLabel.setPadding(0, dp(activity, 12), 0, dp(activity, 6));
        root.addView(presetLabel);
        LinearLayout presets = new LinearLayout(activity);
        presets.setOrientation(LinearLayout.HORIZONTAL);
        for (int color : PRESETS) {
            View dot = new View(activity);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(color);
            d.setStroke(dp(activity, 1), 0x33000000);
            dot.setBackground(d);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(activity, 32), dp(activity, 32));
            lp.setMargins(0, 0, dp(activity, 8), 0);
            dot.setLayoutParams(lp);
            final int c = color;
            dot.setOnClickListener(v -> {
                updating[0] = true;
                result[0] = c;
                Color.colorToHSV(c, hsv);
                hue.setProgress((int) hsv[0]);
                sat.setProgress(Math.round(hsv[1] * 100));
                val.setProgress(Math.round(hsv[2] * 100));
                alp.setProgress(Color.alpha(c) * 100 / 255);
                pd.setColor(c);
                valueText.setText(String.format("#%08X", c));
                updating[0] = false;
            });
            presets.addView(dot);
        }
        root.addView(presets);

        DialogThemeHelper.builder(activity)
                .setTitle(title)
                .setView(root)
                .setPositiveButton(android.R.string.ok, (d, w) -> onPick.accept(result[0]))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** 造一个「标签 + 滑杆」行，行容器存在 tag 里返回，方便外部 addView */
    private static SeekBar seek(Activity a, String label, int progress, int max) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, 0, 0, dp(a, 8));
        TextView t = new TextView(a);
        t.setText(label);
        t.setTextColor(DialogThemeHelper.secondaryText(a));
        t.setTextSize(12);
        row.addView(t);
        SeekBar sb = new SeekBar(a);
        sb.setMax(max);
        sb.setProgress(progress);
        row.addView(sb, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        sb.setTag(TAG_ROW, row);
        return sb;
    }

    private static int dp(Activity a, int v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }
}
