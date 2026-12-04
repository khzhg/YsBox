package com.fongmi.android.tv.ui.dialog;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.setting.Setting;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * 弹窗风格预览选择器：仿内置壁纸选择，5 张小弹窗预览卡，点哪张直接应用。
 * 每张卡按真实风格绘制：背景色/圆角/主文字/次文字/强调色/按钮，所见即所得。
 */
public final class DialogStylePickerDialog {

    /** 与 Setting.getDialogStyle() 的 0~6 一一对应（索引按显示顺序重排） */
    // 0=自定义 1=纯白Material 2=霓虹 3=原始 4=毛玻璃 5=紫夜星尘 6=薄荷青柠
    private static final String[] NAMES = {"自定义", "纯白 Material", "霓虹渐变", "原始", "毛玻璃", "紫夜星尘", "薄荷青柠"};
    // surface, primary, secondary, accent, card(按钮底), radius
    private static final int[] SURFACE = {0xFF1A1D24, 0xFFFFFFFF, 0xFF101A33, 0xFFFFFBFE, 0xFF1E2633, 0xFF1A1428, 0xFF0E2422};
    private static final int[] PRIMARY = {0xFFFFFFFF, 0xFF101216, 0xFFFFFFFF, 0xFF1C1B1F, 0xFFF2F6FC, 0xFFF4F0FF, 0xFFE0FFF6};
    private static final int[] SECONDARY = {0xFFB3B3B3, 0xFF5F6368, 0xFFAAAAFF, 0xFF49454F, 0xFFAEB9C9, 0xFFBDADD9, 0xFF8FC9BB};
    private static final int[] ACCENT = {0xFF4A9EFF, 0xFF6750A4, 0xFFFF006E, 0xFF6750A4, 0xFF8AB4F8, 0xFFC08CFF, 0xFF2FD6A0};
    private static final int[] RADIUS = {20, 20, 20, 20, 20, 20, 20};
    // 卡片/弹窗边框色：比 surface 明显一点，保证「有边框」肉眼可见
    private static final int[] BORDER = {0xFF4A9EFF, 0xFFC9CFDA, 0xFFFFFFFF, 0x00000000, 0xFF8AB4F8, 0xFFC08CFF, 0xFF2FD6A0};

    /** 霓虹三色（与 bg_dialog_neon.xml 完全一致） */
    private static final int[] NEON = {0xFF00D4FF, 0xFF7B61FF, 0xFFFF006E};
    private static final int NEON_INDEX = DialogThemeHelper.STYLE_NEON;
    private static final int ORIGINAL_INDEX = DialogThemeHelper.STYLE_ORIGINAL;
    private static final int ORIGINAL_DARK_INDEX = -1;
    private static final int CUSTOM_INDEX = DialogThemeHelper.STYLE_CUSTOM;
    /** 显示顺序：自定义置顶；白色系只保留「纯白 Material」(1)，删掉 iOS(3)/原始(5) */
    private static final int[] ORDER = {0, 1, 2, 3, 4, 5, 6};
    private static final int BTN_RADIUS = 14;

    public interface Listener {
        void onPick(int style);
    }

    private DialogStylePickerDialog() {
    }

    public static void show(Activity activity, Listener listener) {
        int current = clamp(Setting.getDialogStyle());
        int pad = dp(activity, 14);
        int gap = dp(activity, 10);
        int cardH = dp(activity, 96);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad / 2, pad, 0);

        AlertDialog[] ref = new AlertDialog[1];
        // 自定义档：用用户当前配色覆盖 index 9 的预览数组，所见即所得
        int customBg = Setting.getDialogCustomBg();
        int customText = Setting.getDialogCustomText();
        int customAccent = Setting.getDialogCustomAccent();
        int customBorder = Setting.getDialogCustomBorder();
        SURFACE[CUSTOM_INDEX] = customBg == -1 ? 0xFF1A1D24 : customBg;
        PRIMARY[CUSTOM_INDEX] = customText == -1 ? 0xFFFFFFFF : customText;
        SECONDARY[CUSTOM_INDEX] = customText == -1 ? 0xFFB3B3B3 : customText;
        ACCENT[CUSTOM_INDEX] = customAccent == -1 ? (customBorder == -1 ? 0xFF4A9EFF : customBorder) : customAccent;
        BORDER[CUSTOM_INDEX] = customBorder == -1 ? 0xFF4A9EFF : customBorder;
        for (int idx = 0; idx < ORDER.length; idx++) {
            final int i = ORDER[idx];
            final int style = i;
            FrameLayout cell = new FrameLayout(activity);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cardH);
            cp.setMargins(0, gap, 0, 0);
            cell.setLayoutParams(cp);
            cell.setClickable(true);

            // 弹窗本体预览
            LinearLayout card = new LinearLayout(activity);
            card.setOrientation(LinearLayout.VERTICAL);
            float density = activity.getResources().getDisplayMetrics().density;
            boolean neon = i == NEON_INDEX;
            if (neon) {
                // 渐变边框直接作为卡片背景，内容画在它上面；否则后加的不透明描边层会盖住卡片内容
                GradientDrawable inner = new GradientDrawable();
                inner.setColor(SURFACE[i]);
                inner.setCornerRadius(dp(density, RADIUS[i]));
                card.setBackground(gradientBorder(density, inner, RADIUS[i], Math.max(1, dp(density, 3))));
            } else {
                card.setBackground(cardBackground(density, i, false));
            }
            int cpad = dp(activity, 12);
            card.setPadding(cpad, cpad, cpad, cpad);

            TextView title = new TextView(activity);
            title.setText(NAMES[i]);
            title.setTextColor(PRIMARY[i]);
            title.setTextSize(15);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            card.addView(title);

            TextView body = new TextView(activity);
            body.setText("这是一段弹窗内容示例文字");
            body.setTextColor(SECONDARY[i]);
            body.setTextSize(11);
            body.setPadding(0, dp(activity, 4), 0, dp(activity, 8));
            card.addView(body);

            LinearLayout buttons = new LinearLayout(activity);
            buttons.setOrientation(LinearLayout.HORIZONTAL);
            buttons.setGravity(Gravity.END);
            TextView neg = new TextView(activity);
            neg.setText("取消");
            neg.setTextColor(neon ? Color.WHITE : ACCENT[i]);
            neg.setTextSize(12);
            neg.setPadding(dp(activity, 14), dp(activity, 5), dp(activity, 14), dp(activity, 5));
            neg.setBackground(buttonNormal(density, i, neon, false));
            attachPressEffect(neg, density, i, neon, false);
            buttons.addView(neg);
            TextView pos = new TextView(activity);
            pos.setText("确定");
            pos.setTextColor(neon ? Color.WHITE : ACCENT[i]);
            pos.setTextSize(12);
            pos.setPadding(dp(activity, 14), dp(activity, 5), dp(activity, 14), dp(activity, 5));
            pos.setBackground(buttonNormal(density, i, neon, true));
            attachPressEffect(pos, density, i, neon, true);
            // pos 尚未 addView，getLayoutParams() 为 null，必须显式赋值后再加入父容器
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            plp.setMarginStart(dp(activity, 8));
            pos.setLayoutParams(plp);
            buttons.addView(pos);
            card.addView(buttons);
            cell.addView(card, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            // 选中态：描边 + 勾选（霓虹的渐变边框已画在卡片背景上；原始风格是系统默认无边框，均不叠加）
            if (!neon && i != ORIGINAL_INDEX && i != ORIGINAL_DARK_INDEX) {
                View border = new View(activity);
                border.setBackground(ringBackground(density, i, false));
                // 所有卡片常驻显示边框，不只是选中的
                border.setVisibility(View.VISIBLE);
                cell.addView(border, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            }
            TextView check = new TextView(activity);
            check.setText("\u2713");
            check.setTextSize(22);
            check.setTextColor(Color.WHITE);
            check.setGravity(Gravity.CENTER);
            GradientDrawable cb = new GradientDrawable();
            cb.setColor(ACCENT[i]);
            cb.setCornerRadius(dp(activity, 14));
            check.setBackground(cb);
            FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(dp(activity, 28), dp(activity, 28));
            clp.gravity = Gravity.END | Gravity.TOP;
            clp.setMargins(0, dp(activity, 6), dp(activity, 6), 0);
            check.setLayoutParams(clp);
            check.setVisibility(current == style ? View.VISIBLE : View.GONE);
            cell.addView(check);

            cell.setOnClickListener(v -> {
                if (style == CUSTOM_INDEX) {
                    Setting.putDialogStyle(DialogThemeHelper.STYLE_CUSTOM);
                    try { if (ref[0] != null) ref[0].dismiss(); } catch (Exception ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                    com.fongmi.android.tv.ui.fragment.SettingAppearanceFragment.editDialogColors(activity,
                            () -> { if (listener != null) listener.onPick(DialogThemeHelper.STYLE_CUSTOM); });
                } else {
                    Setting.putDialogStyle(style);
                    try { if (ref[0] != null) ref[0].dismiss(); } catch (Exception ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                    if (listener != null) listener.onPick(style);
                    RefreshEvent.theme();
                }
            });
            root.addView(cell);
        }

        android.widget.ScrollView scroll = new android.widget.ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.addView(root);
        ref[0] = DialogThemeHelper.builder(activity)
                .setTitle("弹窗风格")
                .setView(scroll)
                .setNeutralButton(R.string.theme_export, (d, w) ->
                        com.fongmi.android.tv.utils.ThemeShareUtil.copyToClipboard(activity))
                .setPositiveButton(R.string.theme_import, (d, w) -> showImportDialog(activity, listener))
                .show();
    }

    /** 导入配色：弹出输入框，默认填入剪贴板里的配色码，用户可粘贴他人的码 */
    private static void showImportDialog(Activity activity, Listener listener) {
        android.widget.EditText input = new android.widget.EditText(activity);
        input.setSingleLine(true);
        input.setHint(R.string.theme_import_hint);
        input.setTextSize(14);
        input.setTextColor(DialogThemeHelper.primaryText(activity));
        input.setBackground(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        // 优先带出剪贴板内容，方便直接粘贴
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence clip = cm.getPrimaryClip().getItemAt(0).coerceToText(activity);
                if (clip != null && clip.toString().trim().startsWith("FMTHEME1|")) input.setText(clip.toString().trim());
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        int pad = dp(activity, 20);
        android.widget.FrameLayout box = new android.widget.FrameLayout(activity);
        box.setPadding(pad, dp(activity, 8), pad, 0);
        box.addView(input, new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT));
        DialogThemeHelper.builder(activity)
                .setTitle(R.string.theme_import)
                .setView(box)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    boolean ok = com.fongmi.android.tv.utils.ThemeShareUtil.importCode(input.getText().toString());
                    android.widget.Toast.makeText(activity,
                            ok ? R.string.theme_import_done : R.string.theme_import_bad,
                            android.widget.Toast.LENGTH_SHORT).show();
                    if (ok && listener != null) {
                        listener.onPick(Setting.getDialogStyle());
                        RefreshEvent.theme();
                    }
                })
                .show();
    }

    /** 卡片背景：底色 + 顶部磨砂高光渐变（玻璃质感，减少整块死黑），边框由 ring 提供 */
    private static Drawable cardBackground(float density, int i, boolean neon) {
        GradientDrawable solid = new GradientDrawable();
        solid.setColor(SURFACE[i]);
        solid.setCornerRadius(dp(density, RADIUS[i]));
        // 磨砂高光：顶部一层淡淡的白光，向下渐隐，模拟磨砂玻璃反光
        int hi = DialogThemeHelper.isLight(SURFACE[i]) ? 0x18FFFFFF : 0x14FFFFFF;
        GradientDrawable gloss = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{hi, 0x00FFFFFF});
        gloss.setCornerRadius(dp(density, RADIUS[i]));
        return new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{solid, gloss});
    }

    /** 按钮常态：透明底 + 边框（霓虹主钮为渐变边框） */
    private static Drawable buttonNormal(float density, int i, boolean neon, boolean primary) {
        GradientDrawable inner = new GradientDrawable();
        inner.setColor(0x00000000);
        inner.setCornerRadius(dp(density, BTN_RADIUS));
        if (neon && primary) {
            // 渐变描边需要不透明内层“挖空”，否则整个按钮会被外层渐变填满
            inner.setColor(SURFACE[i]);
            return gradientBorder(density, inner, BTN_RADIUS, Math.max(1, dp(density, 2)));
        }
        int strokeColor = primary ? ACCENT[i] : blend(ACCENT[i], SURFACE[i], 0.30f);
        inner.setStroke(Math.max(1, dp(density, 1)), strokeColor);
        return inner;
    }

    /** 按钮按下：强调色填充（霓虹为三色渐变填充） */
    private static Drawable buttonPressed(float density, int i, boolean neon) {
        GradientDrawable d = new GradientDrawable(
                neon ? GradientDrawable.Orientation.TL_BR : GradientDrawable.Orientation.LEFT_RIGHT,
                neon ? NEON : new int[]{ACCENT[i], ACCENT[i]});
        d.setCornerRadius(dp(density, BTN_RADIUS));
        return d;
    }

    /** 选中外框：霓虹=渐变描边，其余=强调色描边 */
    private static Drawable ringBackground(float density, int i, boolean neon) {
        GradientDrawable inner = new GradientDrawable();
        inner.setCornerRadius(dp(density, RADIUS[i]));
        if (neon) {
            // 渐变环：内层必须用卡片自身的面色填充，才能“挖”出中间区域，
            // 否则整块都会被渐变铺满、挡住卡片内容。
            inner.setColor(SURFACE[i]);
            return gradientBorder(density, inner, RADIUS[i], Math.max(1, dp(density, 3)));
        }
        inner.setColor(Color.TRANSPARENT);
        inner.setStroke(Math.max(1, dp(density, 3)), ACCENT[i]);
        return inner;
    }

    /** 按下时边框与文字一起变化；霓虹主钮的文字也变渐变 */
    private static void attachPressEffect(TextView btn, float density, int i, boolean neon, boolean primary) {
        final boolean hasBorder = !neon || primary;
        final int normalColor = neon ? Color.WHITE : ACCENT[i];
        final int pressedColor = onAccent(ACCENT[i]);
        // 预览卡片不参与真实焦点/渐变着色：按钮字色固定为常态色，避免焦点触发 shader 后
        // 停在渐变深色段（青→紫→粉红）看起来像黑字；霓虹渐变风格在此仅体现为渐变边框。
        btn.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (hasBorder) v.setBackground(buttonPressed(density, i, neon));
                    ((TextView) v).setTextColor(pressedColor);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (hasBorder) v.setBackground(buttonNormal(density, i, neon, primary));
                    ((TextView) v).setTextColor(normalColor);
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    /** 渐变边框 = 外层三色渐变 + 内层镂空缩进 stroke */
    private static Drawable gradientBorder(float density, GradientDrawable inner, int radiusDp, int strokePx) {
        GradientDrawable outer = new GradientDrawable(GradientDrawable.Orientation.TL_BR, NEON);
        outer.setCornerRadius(dp(density, radiusDp));
        inner.setCornerRadius(dp(density, radiusDp));
        LayerDrawable layer = new LayerDrawable(new Drawable[]{outer, inner});
        int s = Math.max(1, strokePx);
        layer.setLayerInset(1, s, s, s, s);
        return layer;
    }

    private static int onAccent(int accent) {
        double lum = 0.299 * Color.red(accent) + 0.587 * Color.green(accent) + 0.114 * Color.blue(accent);
        return lum > 160 ? 0xFF171310 : Color.WHITE;
    }

    private static int clamp(int v) {
        return v < DialogThemeHelper.STYLE_CUSTOM || v >= DialogThemeHelper.STYLE_COUNT ? DialogThemeHelper.STYLE_WHITE : v;
    }

    private static int blend(int a, int b, float f) {
        int ar = Color.red(a), ag = Color.green(a), ab = Color.blue(a);
        int br = Color.red(b), bg = Color.green(b), bb = Color.blue(b);
        return Color.argb(0xFF, (int) (ar + (br - ar) * f), (int) (ag + (bg - ag) * f), (int) (ab + (bb - ab) * f));
    }

    private static int dp(float density, int v) {
        return Math.round(v * density);
    }

    /** 兼容旧调用点：直接传 Activity */
    private static int dp(Activity a, int v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }

    public static String nameOf(int style) {
        return NAMES[clamp(style)];
    }
}