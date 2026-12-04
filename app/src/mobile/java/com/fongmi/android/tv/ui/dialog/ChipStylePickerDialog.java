package com.fongmi.android.tv.ui.dialog;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.setting.Setting;

/**
 * 胶囊背景选择器：4 张卡片（自定义置顶 / 半透明深灰黑 / 白色磨砂 / 跟随弹窗风格）。
 * 点「自定义」打开双色调色盘，一屏同时调背景色与文字色，只需点一次确定。
 * <p>显示顺序与 style 值解耦：{@link #ORDER} 存显示顺序对应的 style 值。</p>
 */
public final class ChipStylePickerDialog {

    // 精简档位：自定义 / 蓝色实底 / 磨砂玻璃 / 深灰磨砂 / 跟随弹窗
    private static final int[] ORDER = {
            ChipThemeHelper.STYLE_CUSTOM,
            ChipThemeHelper.STYLE_AURORA,
            ChipThemeHelper.STYLE_FROST,
            ChipThemeHelper.STYLE_DARK,
            ChipThemeHelper.STYLE_FOLLOW
    };
    private static final String[] NAMES = {"自定义", "蓝色磨砂", "磨砂玻璃", "深灰磨砂", "跟随弹窗风格"};
    private static final String[] DESCS = {
            "用调色盘自定义 6 种颜色",
            "浅磨砂底 + 蓝色填充选中，清爽醒目",
            "浅色磨砂半透 + 深字，柔和通透",
            "深灰磨砂半透 + 白字，沉稳耐看",
            "跟随当前弹窗风格配色，浅底深字 / 深底白字"
    };
    // 与 ORDER 一一对应的预览底色（跟随档按深色弹窗演示）
    private static final int[] PREVIEW_NORMAL = {
            0xFF2B303B,  // 自定义（运行时覆盖）
            0xFFF2F7FD,  // 蓝色磨砂 - 白浅磨砂底
            0xD9F2F4F8,  // 磨砂玻璃 - 浅色半透
            0xB322262F,  // 深灰磨砂 - 深色半透
            0xFF2A2E37   // 跟随（运行时按弹窗风格覆盖）
    };
    private static final int[] PREVIEW_STROKE = {
            0x40FFFFFF,  // 自定义
            0x60B0D4FF,  // 蓝色磨砂 - 淡蓝描边
            0x40FFFFFF,  // 磨砂玻璃 - 淡描边
            0x30FFFFFF,  // 深灰磨砂 - 极淡描边
            0x30FFFFFF   // 跟随
    };
    private static final boolean[] PREVIEW_LIGHT = {false, true, true, false, false};
    // 卡片背景染色（与胶囊预览色解耦）：5 档各异的磨砂色，减少雷同黑卡
    private static final int[] CARD_TINT = {
            0xFF454B5C,  // 自定义 - 石板灰磨砂
            0xFFE4EBF2,  // 蓝色磨砂 - 浅磨砂底
            0xFFD6DEE8,  // 磨砂玻璃 - 浅灰白
            0xFF33404E,  // 深灰磨砂 - 蓝灰
            0xFF1F3D38   // 跟随弹窗 - 墨绿磨砂
    };
    private static final int ACCENT = 0xFF4A9EFF;
    private static final int BLUE_FILL = 0xFF2979FF;  // 蓝色磨砂选中态：蓝色填充

    public interface Listener {
        void onPick(int style);
    }

    private ChipStylePickerDialog() {
    }

    public static void show(Activity activity, Listener listener) {
        int current = Setting.getChipStyle();
        // 旧版本保存的档位（如深色沉稳/渐变融壁）已精简移除，回退到蓝色实底
        boolean inOrder = false;
        for (int s : ORDER) if (s == current) { inOrder = true; break; }
        if (!inOrder) current = ChipThemeHelper.STYLE_AURORA;
        int pad = dp(activity, 14);
        int gap = dp(activity, 10);
        int cardH = dp(activity, 76);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad / 2, pad, 0);

        for (int pos = 0; pos < ORDER.length; pos++) {
            final int style = ORDER[pos];
            FrameLayout cell = new FrameLayout(activity);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, cardH);
            cp.setMargins(0, gap, 0, 0);
            cell.setLayoutParams(cp);
            cell.setClickable(true);

            // 卡片本体
            LinearLayout card = new LinearLayout(activity);
            card.setOrientation(LinearLayout.VERTICAL);
            float density = activity.getResources().getDisplayMetrics().density;
            // 卡片底：每档独立磨砂色 + 顶部高光渐变，减少雷同黑卡
            int cardTint = CARD_TINT[pos];
            if (style == ChipThemeHelper.STYLE_CUSTOM) {
                int cb = Setting.getChipCustomBg();
                cardTint = cb == -1 ? CARD_TINT[0] : cb;
            }
            boolean cardLight = DialogThemeHelper.isLight(cardTint);
            GradientDrawable solid = new GradientDrawable();
            solid.setShape(GradientDrawable.RECTANGLE);
            solid.setCornerRadius(dp(density, 16));
            solid.setColor(cardTint);
            solid.setStroke(Math.max(1, dp(density, 1)), 0x3DFFFFFF);
            // 磨砂玻璃高光：上浅下透，模拟玻璃反光
            GradientDrawable gloss = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x20FFFFFF, 0x00FFFFFF});
            gloss.setShape(GradientDrawable.RECTANGLE);
            gloss.setCornerRadius(dp(density, 16));
            card.setBackground(new android.graphics.drawable.LayerDrawable(
                    new android.graphics.drawable.Drawable[]{solid, gloss}));
            int cpad = dp(activity, 12);
            card.setPadding(cpad, dp(activity, 10), cpad, dp(activity, 10));

            TextView title = new TextView(activity);
            title.setText(NAMES[pos]);
            title.setTextColor(cardLight ? 0xFF1A1E24 : 0xFFF2F4F8);
            title.setTextSize(14);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            card.addView(title);
            TextView desc = new TextView(activity);
            desc.setText(DESCS[pos]);
            desc.setTextColor(cardLight ? 0xFF3A4048 : 0xFFD6DCE8);
            desc.setTextSize(11);
            desc.setPadding(0, dp(activity, 2), 0, dp(activity, 6));
            card.addView(desc);

            // 自定义档：用当前设置色覆盖预览背景
            if (style == ChipThemeHelper.STYLE_CUSTOM) {
                int cb = Setting.getChipCustomBg();
                PREVIEW_NORMAL[pos] = cb == -1 ? 0xFF2A2E37 : cb;
            }

            // 演示胶囊：常态 + 选中态
            LinearLayout chips = new LinearLayout(activity);
            chips.setOrientation(LinearLayout.HORIZONTAL);
            chips.setGravity(Gravity.CENTER_VERTICAL);
            TextView n1 = new TextView(activity);
            n1.setText("普通胶囊");
            styleChip(n1, density, pos, false);
            chips.addView(n1);
            TextView n2 = new TextView(activity);
            n2.setText("选中胶囊");
            styleChip(n2, density, pos, true);
            LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp2.setMarginStart(dp(activity, 8));
            n2.setLayoutParams(lp2);
            chips.addView(n2);
            card.addView(chips);
            cell.addView(card, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            // 卡片边框：选中=1.5dp主色高亮，未选中=1dp低对比中性色，不再满屏亮蓝框
            View border = new View(activity);
            GradientDrawable ring = new GradientDrawable();
            ring.setColor(Color.TRANSPARENT);
            ring.setCornerRadius(dp(density, 16));
            boolean isCurrent = (current == style);
            ring.setStroke(isCurrent ? Math.max(1, Math.round(density * 1.5f)) : Math.max(1, Math.round(density)),
                    isCurrent ? ACCENT : 0x33FFFFFF);
            border.setBackground(ring);
            cell.addView(border, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            TextView check = new TextView(activity);
            check.setText("\u2713");
            check.setTextSize(22);
            check.setTextColor(Color.WHITE);
            check.setGravity(Gravity.CENTER);
            GradientDrawable cb = new GradientDrawable();
            cb.setColor(ACCENT);
            cb.setCornerRadius(dp(activity, 14));
            check.setBackground(cb);
            FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(dp(activity, 28), dp(activity, 28));
            clp.gravity = Gravity.END | Gravity.TOP;
            clp.setMargins(0, dp(activity, 6), dp(activity, 6), 0);
            check.setLayoutParams(clp);
            check.setVisibility(current == style ? View.VISIBLE : View.GONE);
            cell.addView(check);

            cell.setOnClickListener(v -> {
                if (style == ChipThemeHelper.STYLE_CUSTOM) {
                    // 自定义：统一走外观页的 6 色编辑器（与「胶囊配色自定义」同一套逻辑，不再两套存储）
                    Setting.putChipStyle(ChipThemeHelper.STYLE_CUSTOM);
                    com.fongmi.android.tv.ui.fragment.SettingAppearanceFragment.editChipColors(activity,
                            () -> {
                                try { if (listener != null) listener.onPick(ChipThemeHelper.STYLE_CUSTOM); }
                                catch (Exception ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                            });
                } else {
                    Setting.putChipStyle(style);
                    try { if (listener != null) listener.onPick(style); } catch (Exception ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                    RefreshEvent.theme();
                }
            });
            root.addView(cell);
        }

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.addView(root);
        DialogThemeHelper.builder(activity)
                .setTitle("胶囊背景")
                .setView(scroll)
                .show();
    }

    /** 演示胶囊：按位置绘制常态/选中态 */
    private static void styleChip(TextView chip, float density, int pos, boolean selected) {
        int style = ORDER[pos];
        // 「跟随弹窗风格」档：预览必须真实读取当前弹窗风格的表面色/文字色/强调色，
        // 而不是写死深底白字（否则纯白风格下也显示成深底，误导用户）。
        boolean follow = style == ChipThemeHelper.STYLE_FOLLOW;
        int accent = follow ? DialogThemeHelper.accent(chip.getContext()) : ACCENT;
        int normalBg = follow ? DialogThemeHelper.surfaceColor(chip.getContext()) : PREVIEW_NORMAL[pos];
        int stroke = follow ? accent : PREVIEW_STROKE[pos];
        boolean light = follow ? DialogThemeHelper.isLightStyle()
                : (style == ChipThemeHelper.STYLE_CUSTOM
                    ? (Setting.getChipCustomBg() != -1 && DialogThemeHelper.isLight(Setting.getChipCustomBg()))
                    : PREVIEW_LIGHT[pos]);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(density, 8));
        if (selected) {
            if (style == ChipThemeHelper.STYLE_AURORA) {
                // 蓝色磨砂档：选中胶囊 = 蓝色填充
                bg.setColor(BLUE_FILL);
                bg.setStroke(Math.max(1, dp(density, 1)), BLUE_FILL);
                chip.setTextColor(0xFFFFFFFF);
            } else if (ChipThemeHelper.isDesignStyle(style)) {
                ChipThemeHelper.applyDesignSelectedBg(bg, density, 8f, style);
                chip.setTextColor(ChipThemeHelper.designSelectedText(style));
            } else {
                bg.setColor(accent);
                chip.setTextColor(DialogThemeHelper.isLight(accent) ? 0xFF101216 : 0xFFFFFFFF);
            }
        } else {
            bg.setColor(normalBg);
            bg.setStroke(Math.max(1, dp(density, 1)), stroke);
            if (style == ChipThemeHelper.STYLE_CUSTOM) {
                int ct = Setting.getChipCustomText();
                chip.setTextColor(ct != -1 ? ct : (light ? 0xFF101216 : 0xFFF2F4F8));
            } else if (follow) {
                chip.setTextColor(DialogThemeHelper.primaryText(chip.getContext()));
            } else {
                chip.setTextColor(light ? 0xFF101216 : 0xFFF2F4F8);
            }
        }
        chip.setBackground(bg);
        chip.setPadding(dp(density, 12), dp(density, 6), dp(density, 12), dp(density, 6));
        chip.setTextSize(12);
        chip.setSingleLine();
    }

    /** 供设置页显示当前档位名称 */
    public static String nameOf(int style) {
        for (int i = 0; i < ORDER.length; i++) {
            if (ORDER[i] == style) return NAMES[i];
        }
        return NAMES[0];
    }

    private static int dp(float density, int v) {
        return Math.round(v * density);
    }

    private static int dp(Activity a, int v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }
}