package com.fongmi.android.tv.ui.dialog;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.function.IntConsumer;

/**
 * 自定义颜色调色盘：HSV 四滑杆 + 实时预览 + 16 预设色块。
 * <p>{@link #showDual} 在一个对话框里同时调「背景色 + 文字色」，点色块切换编辑目标，
 * 只需点一次确定，避免连弹两个框要点两次。</p>
 */
public final class CustomColorPickerDialog {

    private static final int TAG_ROW = 0x7F010101;

    private static final int[] PRESETS = {
            0xFF000000, 0xFFFFFFFF, 0xFF1C1C1E, 0xFF8A8A8A,
            0xFFFF5252, 0xFFFF8800, 0xFFFFD600, 0xFF4CAF50,
            0xFF00BCD4, 0xFF4A9EFF, 0xFF6750A4, 0xFFE91E63,
            0xFF2A2E37, 0xFF424242, 0xFF00ACC1, 0xFF795548
    };

    private CustomColorPickerDialog() {
    }

    /** 单色调色盘（保留兼容）。 */
    public static void show(Activity a, String title, int current, IntConsumer onPick) {
        final int[] holder = {current};
        build(a, title, new int[]{current}, new String[]{"颜色"}, picked -> {
            holder[0] = picked[0];
            onPick.accept(holder[0]);
        });
    }

    /** 双色调色盘：一屏同时调背景色与文字色，只点一次确定。 */
    public static void showDual(Activity a, String title, int initBg, int initText,
                                final java.util.function.BiConsumer<Integer, Integer> onPick) {
        build(a, title, new int[]{initBg, initText}, new String[]{"胶囊背景色", "胶囊文字色"},
                picked -> onPick.accept(picked[0], picked[1]));
    }

    /** 多色调色盘：一屏同时调 N 种颜色，只点一次确定。 */
    public static void showMulti(Activity a, String title, int[] initColors, String[] labels,
                                 java.util.function.Consumer<int[]> onPick) {
        build(a, title, initColors, labels, onPick);
    }

    /** 通用构建：colors 为待编辑颜色，labels 为对应标签。 */
    private static void build(Activity activity, String title,
                              int[] colors, String[] labels,
                              java.util.function.Consumer<int[]> onPick) {
        Picker p = new Picker(activity, colors.clone(), labels, onPick);
        p.buildView(title);
    }

    /** 内部状态类：把滑杆同步/色块刷新封装成方法，规避 lambda 前向引用。 */
    private static final class Picker {
        final Activity a;
        final int[] colors;
        final String[] labels;
        final java.util.function.Consumer<int[]> onPick;
        int active = 0;
        boolean updating = false;
        final View[] swatches;
        TextView valueText;
        SeekBar hue, sat, val, alp;
        final float[] hsv = new float[3];

        Picker(Activity a, int[] colors, String[] labels, java.util.function.Consumer<int[]> onPick) {
            this.a = a;
            this.colors = colors;
            this.labels = labels;
            this.onPick = onPick;
            this.swatches = new View[colors.length];
        }

        void buildView(String title) {
            int pad = dp(a, 20);
            LinearLayout root = new LinearLayout(a);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setPadding(pad, dp(a, 12), pad, dp(a, 8));

            // 顶部色块：点色块切换当前编辑目标（每行最多3个，自动换行）
            android.widget.GridLayout swatchRow = new android.widget.GridLayout(a);
            swatchRow.setColumnCount(3);
            for (int i = 0; i < colors.length; i++) {
                LinearLayout cell = new LinearLayout(a);
                cell.setOrientation(LinearLayout.VERTICAL);
                View sw = new View(a);
                LinearLayout.LayoutParams swp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(a, 56));
                swp.setMargins(0, 0, 0, dp(a, 6));
                sw.setLayoutParams(swp);
                cell.addView(sw);
                swatches[i] = sw;
                TextView label = new TextView(a);
                label.setText(labels[i]);
                label.setTextColor(DialogThemeHelper.secondaryText(a));
                label.setTextSize(12);
                label.setGravity(Gravity.CENTER);
                cell.addView(label);
                android.widget.GridLayout.LayoutParams cp = new android.widget.GridLayout.LayoutParams();
                cp.width = 0;
                cp.height = android.widget.GridLayout.LayoutParams.WRAP_CONTENT;
                cp.columnSpec = android.widget.GridLayout.spec(i % 3, 1f);
                cp.rowSpec = android.widget.GridLayout.spec(i / 3);
                cp.setMargins(i % 3 == 0 ? 0 : dp(a, 6), dp(a, 6), dp(a, 6), 0);
                cell.setLayoutParams(cp);
                final int idx = i;
                cell.setOnClickListener(v -> {
                    active = idx;
                    syncFromResult();
                    refreshSwatches();
                });
                swatchRow.addView(cell);
            }
            root.addView(swatchRow);

            valueText = new TextView(a);
            valueText.setTextColor(DialogThemeHelper.primaryText(a));
            valueText.setTextSize(13);
            valueText.setGravity(Gravity.CENTER);
            valueText.setPadding(0, dp(a, 10), 0, dp(a, 8));
            root.addView(valueText);

            hue = seek(a, "色相", 0, 360);
            sat = seek(a, "饱和度", 100, 100);
            val = seek(a, "明度", 100, 100);
            alp = seek(a, "透明度", 100, 100);
            root.addView((View) hue.getTag(TAG_ROW));
            root.addView((View) sat.getTag(TAG_ROW));
            root.addView((View) val.getTag(TAG_ROW));
            root.addView((View) alp.getTag(TAG_ROW));

            SeekBar.OnSeekBarChangeListener listener = new SeekBar.OnSeekBarChangeListener() {
                @Override public void onStartTrackingTouch(SeekBar s) { }
                @Override public void onStopTrackingTouch(SeekBar s) { }
                @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                    if (updating) return;
                    hsv[0] = hue.getProgress();
                    hsv[1] = sat.getProgress() / 100f;
                    hsv[2] = val.getProgress() / 100f;
                    int alpha = Math.round(alp.getProgress() * 255f / 100f);
                    int rgb = Color.HSVToColor(hsv);
                    colors[active] = Color.argb(alpha, Color.red(rgb), Color.green(rgb), Color.blue(rgb));
                    valueText.setText(String.format("#%08X", colors[active]));
                    refreshSwatches();
                }
            };
            hue.setOnSeekBarChangeListener(listener);
            sat.setOnSeekBarChangeListener(listener);
            val.setOnSeekBarChangeListener(listener);
            alp.setOnSeekBarChangeListener(listener);

            TextView presetLabel = new TextView(a);
            presetLabel.setText("预设颜色");
            presetLabel.setTextColor(DialogThemeHelper.secondaryText(a));
            presetLabel.setTextSize(12);
            presetLabel.setPadding(0, dp(a, 12), 0, dp(a, 6));
            root.addView(presetLabel);
            LinearLayout presets = new LinearLayout(a);
            presets.setOrientation(LinearLayout.HORIZONTAL);
            for (int color : PRESETS) {
                View dot = new View(a);
                GradientDrawable d = new GradientDrawable();
                d.setShape(GradientDrawable.OVAL);
                d.setColor(color);
                d.setStroke(dp(a, 1), 0x33000000);
                dot.setBackground(d);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(a, 32), dp(a, 32));
                lp.setMargins(0, 0, dp(a, 8), 0);
                dot.setLayoutParams(lp);
                final int c = color;
                dot.setOnClickListener(v -> {
                    colors[active] = c;
                    syncFromResult();
                    refreshSwatches();
                });
                presets.addView(dot);
            }
            root.addView(presets);

            syncFromResult();
            refreshSwatches();

            DialogThemeHelper.builder(a)
                    .setTitle(title)
                    .setView(root)
                    .setPositiveButton(android.R.string.ok, (d, w) -> onPick.accept(colors.clone()))
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        }

        void syncFromResult() {
            int c = colors[active];
            Color.colorToHSV(c, hsv);
            updating = true;
            hue.setProgress(Math.round(hsv[0]));
            sat.setProgress(Math.round(hsv[1] * 100));
            val.setProgress(Math.round(hsv[2] * 100));
            alp.setProgress(Color.alpha(c) * 100 / 255);
            updating = false;
            valueText.setText(String.format("#%08X", c));
        }

        void refreshSwatches() {
            for (int i = 0; i < swatches.length; i++) {
                GradientDrawable gd = new GradientDrawable();
                gd.setCornerRadius(dp(a, 10));
                gd.setColor(colors[i]);
                gd.setStroke(dp(a, i == active ? 3 : 1),
                        i == active ? DialogThemeHelper.accent(a) : 0x33000000);
                swatches[i].setBackground(gd);
            }
        }
    }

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