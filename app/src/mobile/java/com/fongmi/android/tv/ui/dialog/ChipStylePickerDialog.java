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

    // 显示顺序：自定义置顶，然后是原 3 档
    private static final int[] ORDER = {
            ChipThemeHelper.STYLE_CUSTOM,
            ChipThemeHelper.STYLE_DARK,
            ChipThemeHelper.STYLE_GLASS,
            ChipThemeHelper.STYLE_FOLLOW
    };
    private static final String[] NAMES = {"自定义", "半透明深灰黑", "白色磨砂玻璃", "跟随弹窗风格"};
    private static final String[] DESCS = {
            "用调色盘自定义背景色与文字色",
            "胶囊铺半透明深灰黑，暗色界面首选",
            "胶囊铺白色磨砂玻璃，亮色界面首选",
            "浅色弹窗自动用白磨砂，深色弹窗自动用深灰黑"
    };
    // 与 ORDER 一一对应的预览底色（跟随档按深色弹窗演示）
    private static final int[] PREVIEW_NORMAL = {
            0xFF2A2E37,  // 自定义（运行时覆盖）
            0x8014181F,  // 深灰黑
            0x40FFFFFF,  // 白磨砂
            0x8014181F   // 跟随（按暗色演示）
    };
    private static final int[] PREVIEW_STROKE = {
            0x50FFFFFF, 0x26FFFFFF, 0x26FFFFFF, 0x26FFFFFF
    };
    private static final boolean[] PREVIEW_LIGHT = {false, false, true, false};
    private static final int ACCENT = 0xFF4A9EFF;

    public interface Listener {
        void onPick(int style);
    }

    private ChipStylePickerDialog() {
    }

    public static void show(Activity activity, Listener listener) {
        int current = Setting.getChipStyle();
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
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xFF14181F);
            bg.setCornerRadius(dp(density, 16));
            bg.setStroke(Math.max(1, dp(density, 1)), 0x40FFFFFF);
            card.setBackground(bg);
            int cpad = dp(activity, 12);
            card.setPadding(cpad, dp(activity, 10), cpad, dp(activity, 10));

            TextView title = new TextView(activity);
            title.setText(NAMES[pos]);
            title.setTextColor(0xFFF2F4F8);
            title.setTextSize(14);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            card.addView(title);
            TextView desc = new TextView(activity);
            desc.setText(DESCS[pos]);
            desc.setTextColor(0xFFA8B0C0);
            desc.setTextSize(10);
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

            // 选中态：强调色描边 + 勾选角标
            View border = new View(activity);
            GradientDrawable ring = new GradientDrawable();
            ring.setColor(Color.TRANSPARENT);
            ring.setCornerRadius(dp(density, 16));
            ring.setStroke(Math.max(1, dp(density, 3)), ACCENT);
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
                    // 自定义：一个对话框同时调背景色+文字色，只点一次确定
                    int initBg = Setting.getChipCustomBg();
                    int initText = Setting.getChipCustomText();
                    int defBg = 0xFF2A2E37;
                    int defText = 0xFFFFFFFF;
                    CustomColorPickerDialog.showDual(activity, "自定义胶囊配色",
                            initBg == -1 ? defBg : initBg,
                            initText == -1 ? defText : initText,
                            (bgColor, txtColor) -> {
                                Setting.putChipCustomBg(bgColor);
                                Setting.putChipCustomText(txtColor);
                                Setting.putChipStyle(ChipThemeHelper.STYLE_CUSTOM);
                                try { if (listener != null) listener.onPick(ChipThemeHelper.STYLE_CUSTOM); }
                                catch (Exception ignored) {}
                                RefreshEvent.theme();
                            });
                } else {
                    Setting.putChipStyle(style);
                    try { if (listener != null) listener.onPick(style); } catch (Exception ignored) {}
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
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(density, 8));
        if (selected) {
            bg.setColor(ACCENT);
            chip.setTextColor(Color.WHITE);
        } else {
            bg.setColor(PREVIEW_NORMAL[pos]);
            bg.setStroke(Math.max(1, dp(density, 1)), PREVIEW_STROKE[pos]);
            if (ORDER[pos] == ChipThemeHelper.STYLE_CUSTOM) {
                int ct = Setting.getChipCustomText();
                chip.setTextColor(ct != -1 ? ct : (PREVIEW_LIGHT[pos] ? 0xFF101216 : 0xFFF2F4F8));
            } else {
                chip.setTextColor(PREVIEW_LIGHT[pos] ? 0xFF101216 : 0xFFF2F4F8);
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