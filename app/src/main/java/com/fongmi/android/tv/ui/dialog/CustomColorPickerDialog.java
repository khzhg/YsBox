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
            // 中性基础（干净耐看）
            0xFF1A1D24, 0xFF2B303B, 0xFF6B7280, 0xFFFFFFFF,
            // 蓝色系（沉稳主色）
            0xFF3E6A9E, 0xFF4A7BB8, 0xFF5C8CC8, 0xFF7FA8D4,
            // 暖色系（低饱和）
            0xFFB08D57, 0xFF8A7D68, 0xFFC08552, 0xFF9C6B5A,
            // 绿色 / 紫色（柔和）
            0xFF5C8A72, 0xFF7A8B6F, 0xFF7E6BA8, 0xFFA99BC9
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
        // 胶囊配色专用：0=未选中（colors[0..3]）, 1=选中（colors[4..7]）
        int chipTarget = 0;
        boolean chipDual = false; // colors 是否为 8 色双胶囊模式
        boolean updating = false;
        final View[] swatches;
        TextView valueText;
        /** 综合预览图：模拟一个弹窗（边框+背景+标题文字+胶囊），随颜色编辑实时更新 */
        LinearLayout previewCard;
        TextView previewTitle;
        TextView previewChip;
        TextView previewChipUnselected;
        TextView previewPos;
        TextView previewNeg;
        View previewActiveTarget;
        SeekBar hue, sat, val, alp;
        final float[] hsv = new float[3];

        Picker(Activity a, int[] colors, String[] labels, java.util.function.Consumer<int[]> onPick) {
            this.a = a;
            this.colors = colors;
            this.labels = labels;
            this.onPick = onPick;
            this.swatches = new View[colors.length];
            // 8 色且标签含选中→双胶囊模式；每幕只展示 4 个色块
            this.chipDual = colors.length == 8 && labels.length == 8;
        }
        /** 色块索引 -> colors 真实索引 */
        int realIndex(int i) {
            return chipDual ? chipTarget * 4 + i : i;
        }
        /** 当前可见色块数 */
        int visibleCount() {
            return chipDual ? 4 : colors.length;
        }

        void buildView(String title) {
            int pad = dp(a, 20);
            // 根布局包 ScrollView：6 色弹窗内容多（预览+6色块+4滑杆+预设），
            // 小屏上不再把「预设颜色」挤出可视区。
            android.widget.ScrollView scroll = new android.widget.ScrollView(a);
            scroll.setVerticalScrollBarEnabled(true);
            // 明确高度上限（屏幕 62%），内容超出时真正可滚动，预览/预设不再被挤出
            int maxH = Math.round(a.getResources().getDisplayMetrics().heightPixels * 0.62f);
            LinearLayout root = new LinearLayout(a);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setPadding(pad, dp(a, 12), pad, dp(a, 8));
            scroll.addView(root, new android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.WRAP_CONTENT));
            scroll.setLayoutParams(new android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT, maxH));

            // 综合预览图：模拟弹窗实际观感（边框/背景/标题文字/强调色/胶囊/胶囊文字）
            buildPreview(root);

            // 顶部色块：点色块切换当前编辑目标（每行最多3个，自动换行）
            android.widget.GridLayout swatchRow = new android.widget.GridLayout(a);
            swatchRow.setColumnCount(3);
            for (int i = 0; i < visibleCount(); i++) {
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
                    colors[realIndex(active)] = Color.argb(alpha, Color.red(rgb), Color.green(rgb), Color.blue(rgb));
                    valueText.setText(labels[realIndex(active)] + "  " + String.format("#%08X", colors[realIndex(active)]));
                    refreshSwatches();
                }
            };
            hue.setOnSeekBarChangeListener(listener);
            sat.setOnSeekBarChangeListener(listener);
            val.setOnSeekBarChangeListener(listener);
            alp.setOnSeekBarChangeListener(listener);

            // ── 推荐配色方案：一键套用一整套协调色（仅 6 色弹窗/胶囊调色盘显示）──
            if (colors.length >= 6) {
                TextView schemeLabel = new TextView(a);
                schemeLabel.setText("推荐配色方案（一键套用）");
                schemeLabel.setTextColor(DialogThemeHelper.secondaryText(a));
                schemeLabel.setTextSize(12);
                schemeLabel.setPadding(0, dp(a, 12), 0, dp(a, 6));
                root.addView(schemeLabel);
                android.widget.LinearLayout schemeRow = new android.widget.LinearLayout(a);
                schemeRow.setOrientation(LinearLayout.HORIZONTAL);
                String[] schemeNames = {"深蓝", "石墨", "暖棕", "青绿"};
                for (int si = 0; si < schemeNames.length; si++) {
                    final int sc = si;
                    TextView chip = new TextView(a);
                    chip.setText(schemeNames[si]);
                    chip.setTextSize(12);
                    chip.setGravity(Gravity.CENTER);
                    chip.setPadding(dp(a, 12), dp(a, 7), dp(a, 12), dp(a, 7));
                    GradientDrawable cd = new GradientDrawable();
                    cd.setCornerRadius(dp(a, 14));
                    cd.setColor(0xFF2B303B);
                    cd.setStroke(Math.max(1, Math.round(dp(a, 1))), 0x55FFFFFF);
                    chip.setBackground(cd);
                    chip.setTextColor(0xFFE8ECF2);
                    android.widget.LinearLayout.LayoutParams clp = new android.widget.LinearLayout.LayoutParams(
                            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    clp.setMargins(si == 0 ? 0 : dp(a, 6), 0, 0, 0);
                    chip.setLayoutParams(clp);
                    chip.setOnClickListener(v -> applyScheme(sc));
                    schemeRow.addView(chip);
                }
                root.addView(schemeRow);
            }
            TextView presetLabel = new TextView(a);
            presetLabel.setText("预设颜色");
            presetLabel.setTextColor(DialogThemeHelper.secondaryText(a));
            presetLabel.setTextSize(12);
            presetLabel.setPadding(0, dp(a, 12), 0, dp(a, 6));
            root.addView(presetLabel);
            android.widget.GridLayout presets = new android.widget.GridLayout(a);
            presets.setColumnCount(6);
            presets.setUseDefaultMargins(false);
            for (int color : PRESETS) {
                View dot = new View(a);
                GradientDrawable d = new GradientDrawable();
                d.setShape(GradientDrawable.OVAL);
                d.setColor(color);
                d.setStroke(dp(a, 1), 0x33000000);
                dot.setBackground(d);
                android.widget.GridLayout.LayoutParams lp = new android.widget.GridLayout.LayoutParams();
                lp.width = dp(a, 34);
                lp.height = dp(a, 34);
                lp.columnSpec = android.widget.GridLayout.spec(java.lang.Integer.MIN_VALUE);
                lp.setMargins(dp(a, 3), 0, dp(a, 3), dp(a, 6));
                dot.setLayoutParams(lp);
                final int c = color;
                dot.setOnClickListener(v -> {
                    colors[realIndex(active)] = c;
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
                    .setView(scroll)
                    .setPositiveButton(android.R.string.ok, (d, w) -> onPick.accept(colors.clone()))
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        }

        /** 构建综合预览图：一个模拟弹窗卡片，内含标题 + 选中/未选中胶囊 */
        void buildPreview(LinearLayout root) {
            previewCard = new LinearLayout(a);
            previewCard.setOrientation(LinearLayout.VERTICAL);
            previewCard.setGravity(Gravity.CENTER_HORIZONTAL);
            previewCard.setPadding(dp(a, 16), dp(a, 14), dp(a, 16), dp(a, 14));
            LinearLayout.LayoutParams cpl = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cpl.bottomMargin = dp(a, 12);
            previewCard.setLayoutParams(cpl);
            // 点弹窗卡片空白处 = 调「弹窗背景」，点标题 = 调「弹窗文字」
            previewCard.setOnClickListener(v -> setActive("弹窗背景|背景色", previewCard));
            previewCard.setClickable(true);
            previewTitle = new TextView(a);
            previewTitle.setText("预览 · 点我调弹窗标题");
            previewTitle.setTextSize(15);
            previewTitle.setGravity(Gravity.CENTER);
            previewTitle.setOnClickListener(v -> setActive("弹窗文字|文字色", previewTitle));
            previewCard.addView(previewTitle);
            LinearLayout chipRow = new LinearLayout(a);
            chipRow.setOrientation(LinearLayout.HORIZONTAL);
            chipRow.setGravity(Gravity.CENTER);
            chipRow.setPadding(0, dp(a, 12), 0, 0);
            // 未选中胶囊 = 常态（调胶囊背景）；选中胶囊 = 点击态（调胶囊文字/强调色描边）
            previewChipUnselected = new TextView(a);
            previewChipUnselected.setText("未选中");
            previewChipUnselected.setTextSize(13);
            previewChipUnselected.setPadding(dp(a, 16), dp(a, 8), dp(a, 16), dp(a, 8));
            previewChipUnselected.setBackground(new GradientDrawable());
            // 点胶囊只切换预览高亮，不锁定调色目标
            previewChipUnselected.setOnClickListener(v -> {
                if (chipDual) { chipTarget = 0; active = 0; syncFromResult(); refreshSwatches(); }
                previewActiveTarget = previewChipUnselected;
                refreshPreview();
            });
            LinearLayout.LayoutParams unParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            unParams.rightMargin = dp(a, 8);
            previewChipUnselected.setLayoutParams(unParams);
            chipRow.addView(previewChipUnselected);
            previewChip = new TextView(a);
            previewChip.setText("选中");
            previewChip.setTextSize(13);
            previewChip.setPadding(dp(a, 16), dp(a, 8), dp(a, 16), dp(a, 8));
            previewChip.setBackground(new GradientDrawable());
            previewChip.setOnClickListener(v -> {
                if (chipDual) { chipTarget = 1; active = 0; syncFromResult(); refreshSwatches(); }
                previewActiveTarget = previewChip;
                refreshPreview();
            });
            chipRow.addView(previewChip);
            previewCard.addView(chipRow);
            // 确定/取消按钮 = 强调色
            LinearLayout btnRow = new LinearLayout(a);
            btnRow.setOrientation(LinearLayout.HORIZONTAL);
            btnRow.setGravity(Gravity.END);
            btnRow.setPadding(0, dp(a, 12), 0, 0);
            previewNeg = new TextView(a);
            previewNeg.setText("取消");
            previewNeg.setTextSize(12);
            previewNeg.setPadding(dp(a, 14), dp(a, 5), dp(a, 14), dp(a, 5));
            previewNeg.setBackground(new GradientDrawable());
            previewNeg.setOnClickListener(v -> setActive("强调色", previewNeg));
            btnRow.addView(previewNeg);
            previewPos = new TextView(a);
            previewPos.setText("确定");
            previewPos.setTextSize(12);
            previewPos.setPadding(dp(a, 14), dp(a, 5), dp(a, 14), dp(a, 5));
            previewPos.setBackground(new GradientDrawable());
            previewPos.setOnClickListener(v -> setActive("强调色", previewPos));
            LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            pp.setMarginStart(dp(a, 8));
            previewPos.setLayoutParams(pp);
            btnRow.addView(previewPos);
            previewCard.addView(btnRow);
            root.addView(previewCard);
        }
        /** 按标签关键字切到对应色槽；多个候选以 "|" 分隔按顺序匹配。点预览元素直接调该颜色。 */
        void setActive(String keywords, View target) {
            for (String kw : keywords.split("\\|")) {
                for (int i = 0; i < labels.length; i++) {
                    if (labels[i] != null && labels[i].contains(kw)) {
                        active = i;
                        previewActiveTarget = target;
                        syncFromResult();
                        refreshSwatches();
                        return;
                    }
                }
            }
        }

        /** 预览随当前编辑色实时刷新：按 labels 顺序的颜色映射渲染弹窗/胶囊 */
        void refreshPreview() {
            if (previewCard == null) return;
            // 按标签区分调色盘类型（不再靠颜色数量，避免弹窗配色从6色减到4色后被误判）：
            //   isDialog  = 弹窗配色（弹窗边框/背景/文字/强调）→ 大预览卡用这些色
            //   chipDual  = 胶囊配色 8 色（未选中4 + 选中4）→ 大卡用主题色，胶囊各用自己4色
            //   其余（单色/逐字高亮等）→ 大卡用主题色
            boolean isDialog = labels.length >= 1 && labels[0] != null && labels[0].contains("弹窗边框");
            boolean chipPalette = labels.length >= 1 && labels[0] != null && labels[0].contains("背景色") && !labels[0].contains("弹窗");
            boolean dual = !isDialog; // 非弹窗调色盘：大卡用主题色
            int border, bg, text, accent, chipBg, chipText;
            if (isDialog) {
                border = colorAt("弹窗边框", 0);
                bg = colorAt("弹窗背景", 1);
                text = colorAt("弹窗文字", 2);
                accent = colorAt("强调色", 3);
                chipBg = colorAt("胶囊背景", 1);
                chipText = colorAt("胶囊文字", 2);
            } else {
                border = DialogThemeHelper.accent(a);
                bg = DialogThemeHelper.surfaceColor(a);
                text = DialogThemeHelper.primaryText(a);
                accent = colors.length >= 4 ? colors[3] : DialogThemeHelper.accent(a);
                chipBg = colors.length >= 1 ? colors[0] : bg;
                chipText = colors.length >= 2 ? colors[1] : text;
                if (chipPalette) {
                    if (colors.length >= 3) border = colors[2];
                    // 单档 4 色胶囊（非 8 色双胶囊）：大卡也跟随胶囊背景/文字
                    if (!chipDual) { bg = chipBg; text = chipText; }
                }
            }
            GradientDrawable cardBg = new GradientDrawable();
            cardBg.setCornerRadius(dp(a, 14));
            cardBg.setColor(bg);
            cardBg.setStroke(Math.max(1, Math.round(a.getResources().getDisplayMetrics().density * 1.5f)), border);
            previewCard.setBackground(cardBg);
            previewTitle.setTextColor(text);
            // 未选中胶囊 = 常态：胶囊背景填充 + 胶囊文字；选中胶囊 = 点击态：强调色渐变 + 文字色字
            // 两个胶囊各自独立 4 色：未选中=colors[0..3]，选中=colors[4..7]
            if (chipDual) {
                renderChip(previewChipUnselected, colors[0], colors[1], colors[2], colors[3]);
                renderChip(previewChip, colors[4], colors[5], colors[6], colors[7]);
            } else {
                if (previewChipUnselected != null && previewChipUnselected.getBackground() instanceof GradientDrawable) {
                    GradientDrawable ug = (GradientDrawable) previewChipUnselected.getBackground();
                    ug.setCornerRadius(dp(a, 10));
                    ug.setColor(chipBg);
                    ug.setStroke(dp(a, 1), border);
                    previewChipUnselected.setTextColor(chipText);
                }
                if (previewChip != null && previewChip.getBackground() instanceof GradientDrawable) {
                    GradientDrawable sg = (GradientDrawable) previewChip.getBackground();
                    sg.setCornerRadius(dp(a, 10));
                    sg.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
                    sg.setColors(new int[]{accent, chipBg});
                    sg.setStroke(dp(a, 1), border);
                    previewChip.setTextColor(chipText);
                }
            }
            // 确定/取消按钮：强调色文字 + 透明底
            if (previewPos != null && previewNeg != null) {
                previewPos.setTextColor(accent);
                previewNeg.setTextColor(accent);
                GradientDrawable pd = new GradientDrawable();
                pd.setCornerRadius(dp(a, 8));
                pd.setColor(0x00000000);
                previewPos.setBackground(pd);
                GradientDrawable nd = new GradientDrawable();
                nd.setCornerRadius(dp(a, 8));
                nd.setColor(0x00000000);
                previewNeg.setBackground(nd);
            }
            // 当前点击的预览元素：外圈高亮框，明确告知正在调哪个
            View[] targets = {previewCard, previewTitle, previewChipUnselected, previewChip, previewPos, previewNeg};
            for (View t : targets) {
                if (t == null) continue;
                if (t instanceof TextView) {
                    // 不改背景（会覆盖胶囊/按钮配色），用文字加粗表达选中
                    ((TextView) t).setTypeface(null, t == previewActiveTarget ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
                }
            }
        }

        /** 单个胶囊渲染：背景/文字/描边/强调四色独立 */
        void renderChip(TextView chip, int bgColor, int textColor, int strokeColor, int accentColor) {
            if (chip == null || !(chip.getBackground() instanceof GradientDrawable)) return;
            GradientDrawable gd = (GradientDrawable) chip.getBackground();
            gd.setCornerRadius(dp(a, 10));
            gd.setColor(bgColor);
            int stroke = (strokeColor == 0x00000000) ? accentColor : strokeColor;
            gd.setStroke(Math.max(1, dp(a, 1)), stroke);
            chip.setTextColor(textColor);
        }
        /** 按标签关键字在 colors 中找对应颜色，找不到按索引兜底 */
        int colorAt(String keyword, int fallbackIndex) {
            for (int i = 0; i < labels.length; i++) {
                if (labels[i] != null && labels[i].contains(keyword)) return colors[i];
            }
            return colors[Math.min(fallbackIndex, colors.length - 1)];
        }

        void syncFromResult() {
            int c = colors[realIndex(active)];
            Color.colorToHSV(c, hsv);
            updating = true;
            hue.setProgress(Math.round(hsv[0]));
            sat.setProgress(Math.round(hsv[1] * 100));
            val.setProgress(Math.round(hsv[2] * 100));
            alp.setProgress(Color.alpha(c) * 100 / 255);
            updating = false;
            valueText.setText(labels[realIndex(active)] + "  " + String.format("#%08X", c));
        }

        /** 一键套用推荐配色：按当前调色盘类型，把一整套协调色写入所有槽位。 */
        void applyScheme(int scheme) {
            // 方案表：{主色, 深色底, 浅色字, 强调色, 次底, 选中字}
            int[][] schemes = {
                {0xFF4A7BB8, 0xFF141B2A, 0xFFE8ECF2, 0xFF5C8CC8, 0xFF3E6A9E, 0xFFFFFFFF}, // 深蓝
                {0xFF5A6270, 0xFF1C2028, 0xFFEDEFF2, 0xFF8B95A5, 0xFF2B303B, 0xFFFFFFFF}, // 石墨
                {0xFFB08D57, 0xFF221D18, 0xFFF1E9DB, 0xFFC08552, 0xFF8A7D68, 0xFFFFFFFF}, // 暖棕
                {0xFF5C8A72, 0xFF12221C, 0xFFE4F0E9, 0xFF6FA388, 0xFF3F6B58, 0xFFFFFFFF}  // 青绿
            };
            int[] set = schemes[Math.min(scheme, schemes.length - 1)];
            // 胶囊配色标签：背景色/文字色/描边色/强调色/选中背景/选中文字
            if (labels.length >= 6 && labels[0] != null && labels[0].contains("背景色")) {
                colors[0] = set[1]; // 背景=深色底
                colors[1] = set[2]; // 文字=浅色字
                colors[2] = set[0]; // 描边=主色
                colors[3] = set[3]; // 强调色
                colors[4] = set[4]; // 选中背景=次底
                colors[5] = set[5]; // 选中文字
            } else {
                // 弹窗配色标签：弹窗边框/弹窗背景/弹窗文字/强调色/胶囊背景/胶囊文字
                for (int i = 0; i < Math.min(6, colors.length); i++) colors[i] = set[i];
            }
            active = 0;
            syncFromResult();
            refreshSwatches();
        }
                void refreshSwatches() {
            for (int i = 0; i < visibleCount(); i++) {
                GradientDrawable gd = new GradientDrawable();
                gd.setCornerRadius(dp(a, 10));
                gd.setColor(colors[realIndex(i)]);
                gd.setStroke(dp(a, i == active ? 3 : 1),
                        i == active ? DialogThemeHelper.accent(a) : 0x33000000);
                swatches[i].setBackground(gd);
            }
            refreshPreview();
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
        // 拖动滑杆时禁止【所有】父层（尤其外层 ScrollView）抢触摸，否则滑杆"拖不动"。
        // 之前只拦直接父 LinearLayout，真正会 intercept 的 ScrollView 没拦到，故无效。
        sb.setOnTouchListener((v, ev) -> {
            int action = ev.getActionMasked();
            boolean disallow = action != android.view.MotionEvent.ACTION_UP
                    && action != android.view.MotionEvent.ACTION_CANCEL;
            android.view.ViewParent p = v.getParent();
            while (p instanceof android.view.ViewGroup) {
                ((android.view.ViewGroup) p).requestDisallowInterceptTouchEvent(disallow);
                p = p.getParent();
            }
            return false;
        });
        row.addView(sb, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        sb.setTag(TAG_ROW, row);
        return sb;
    }

    private static int dp(Activity a, int v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }
}