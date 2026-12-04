package com.fongmi.android.tv.ui.dialog;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.annotation.AttrRes;
import androidx.annotation.ColorInt;
import androidx.annotation.Nullable;
import androidx.annotation.StyleRes;
import androidx.core.content.ContextCompat;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.setting.Setting;

/** 统一弹窗主题入口：所有自绘裸 Dialog / DialogFragment 都从这里取主题与语义色。 */
public final class DialogThemeHelper {

    // ── 弹窗风格索引（按显示顺序；改风格只动这里，所有 switch 自动跟随）──
    public static final int STYLE_CUSTOM = 0;   // 自定义配色
    public static final int STYLE_WHITE = 1;    // 纯白 Material
    public static final int STYLE_NEON = 2;     // 霓虹渐变
    public static final int STYLE_ORIGINAL = 3; // 原始（系统默认）
    public static final int STYLE_FROST = 4;    // 毛玻璃
    public static final int STYLE_VIOLET = 5;   // 紫夜星尘
    public static final int STYLE_MINT = 6;     // 薄荷青柠
    public static final int STYLE_COUNT = 7;    // 风格总数
    public static boolean isCustom() { return Setting.getDialogStyle() == STYLE_CUSTOM; }

    private DialogThemeHelper() {}

    /** 普通弹窗主题（带 5 种风格的语义色与按钮样式） */
    @StyleRes public static int getTheme() {
        if (isCustom()) return isCustomLight() ? R.style.Theme_App_DialogIOS : R.style.Theme_App_DialogAmoled;
        switch (Setting.getDialogStyle()) {
            case STYLE_WHITE: return R.style.Theme_App_DialogWhite;
            case STYLE_NEON: return R.style.Theme_App_DialogNeon;
            case STYLE_ORIGINAL: return R.style.Theme_App_DialogOriginal;
            case STYLE_FROST: return R.style.Theme_App_DialogFrost;
            case STYLE_VIOLET: return R.style.Theme_App_DialogViolet;
            case STYLE_MINT: return R.style.Theme_App_DialogMint;
            default: return R.style.Theme_App_DialogIOS;
        }
    }

    /** 音乐播放器专用：始终深色弹窗（歌曲页本体是深色沉浸风，白底会吞掉浅色文字） */
    @StyleRes public static int getMusicDarkTheme() {
        return R.style.Theme_App_DialogAmoled;
    }

    /** BottomSheet 弹窗专用 overlay：parent=ThemeOverlay.Material3.BottomSheetDialog，
        携带 bottomSheetStyle 白底；BaseBottomSheetDialog.getTheme() 应该用它 */
    @StyleRes public static int getSheetOverlay() {
        if (isCustom()) return isCustomLight() ? R.style.ThemeOverlay_FongMi_Sheet_White : R.style.ThemeOverlay_FongMi_Sheet_Dark;
        // BottomSheet 底色跟随 9 种弹窗风格的深浅：暗色风格（星尘/AMOLED/霓虹/雾/紫/深黑）用暗 sheet，
        // 浅色风格（White/iOS/Original）用白 sheet；文字色走 ?attr/colorOnSurface 保证可读，
        // 避免「渐变暗色主题弹白窗」的割裂感。
        switch (Setting.getDialogStyle()) {
            case STYLE_WHITE:
            case STYLE_ORIGINAL:
                return R.style.ThemeOverlay_FongMi_Sheet_White;
            case STYLE_NEON:
            case STYLE_FROST:
            case STYLE_VIOLET:
            case STYLE_MINT:
            default:
                return R.style.ThemeOverlay_FongMi_Sheet_Dark;
        }
    }
    /** 纯语义色 overlay：给 BottomSheet / SideSheet 用 ContextThemeWrapper 叠加 */
    @StyleRes public static int getOverlay() {
        if (isCustom()) return isCustomLight() ? R.style.ThemeOverlay_FongMi_Dialog_IOS : R.style.ThemeOverlay_FongMi_Dialog_Amoled;
        switch (Setting.getDialogStyle()) {
            case STYLE_WHITE: return R.style.ThemeOverlay_FongMi_Dialog_White;
            case STYLE_NEON: return R.style.ThemeOverlay_FongMi_Dialog_Neon;
            case STYLE_ORIGINAL: return R.style.ThemeOverlay_FongMi_Dialog_Original;
            case STYLE_FROST: return R.style.ThemeOverlay_FongMi_Dialog_Frost;
            case STYLE_VIOLET: return R.style.ThemeOverlay_FongMi_Dialog_Violet;
            case STYLE_MINT: return R.style.ThemeOverlay_FongMi_Dialog_Mint;
            default: return R.style.ThemeOverlay_FongMi_Dialog_IOS;
        }
    }

    /** 透明窗口变体：给 loading / 原 Theme_Translucent_NoTitleBar 的自绘弹窗 */
    @StyleRes public static int getTranslucentTheme() {
        if (isCustom()) return isCustomLight() ? R.style.Theme_App_DialogIOS_Translucent : R.style.Theme_App_DialogAmoled_Translucent;
        switch (Setting.getDialogStyle()) {
            case STYLE_WHITE: return R.style.Theme_App_DialogWhite_Translucent;
            case STYLE_NEON: return R.style.Theme_App_DialogNeon_Translucent;
            case STYLE_ORIGINAL: return R.style.Theme_App_DialogClassic_Translucent;
            case STYLE_FROST: return R.style.Theme_App_DialogClassic_Translucent;
            case STYLE_VIOLET: return R.style.Theme_App_DialogClassic_Translucent;
            case STYLE_MINT: return R.style.Theme_App_DialogMint_Translucent;
            default: return R.style.Theme_App_DialogIOS_Translucent;
        }
    }

    /** 当前风格的按钮边框资源（常态=透明底+风格色边框；按下=风格色填充） */
    public static int btnStyleRes() {
        switch (Setting.getDialogStyle()) {
            case STYLE_WHITE: return R.drawable.dialog_btn_style_white;
            case STYLE_NEON: return R.drawable.dialog_btn_style_neon;
            case STYLE_ORIGINAL:
            case STYLE_FROST:
            case STYLE_VIOLET:
            case STYLE_MINT: return R.drawable.dialog_btn_style_classic;
            default: return R.drawable.dialog_btn_style_ios;
        }
    }

    /**
     * 统一自绘裸 Dialog 的窗口外观：透明底 + 标准暗化遮罩。
     * 只管外观，不改窗口尺寸与位置；调用方仍自行设置 width/height/gravity。
     * 注意：不能把这些写进 getTheme() 的 5 个 style —— 它们同时被
     * BaseActivity.applyDialogTheme() 用作整个 Activity 主题，加入 windowIsFloating
     * 会让 App 主界面变成浮动窗口。故改为逐窗口显式调用。
     */
    public static void applyStandardWindow(@Nullable Window window) {
        if (window == null) return;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(0.32f);
    }

    /**
     * 统一弹窗工厂：App 内所有 MaterialAlertDialog 都应通过它创建，而不是各自
     * new MaterialAlertDialogBuilder(activity)。原因：Activity 主主题里没有定义
     * materialAlertDialogTheme，直接 new 会回退到 Material 默认白底 + 默认宽度，
     * 导致切换弹窗风格时这些弹窗毫无反应（这就是"弹窗不统一"的根因）。
     *
     * 用法：把 new MaterialAlertDialogBuilder(x) 换成 DialogThemeHelper.builder(x)，
     * 其余链式调用 .setTitle(...).setMessage(...).show() 全部保持不变。
     *
     * 注意：只服务于 App 内弹窗。HK 小程序的弹窗需要真正的全局窗口，走各自的
     * 裸 new Dialog，不经过这里，不要改成调用本方法。
     */
    public static com.google.android.material.dialog.MaterialAlertDialogBuilder builder(Context ctx) {
        return new Builder(ctx);
    }

    /**
     * 带统一尺寸 + 统一按钮边框的 Material 弹窗 Builder。
     *
     * 只在 create() 里套用 applyDialogSize —— create() 是虚方法，即使调用方写成
     * builder(ctx).setTitle(..).show()（静态类型退回基类），基类 show() 内部仍会
     * 回调到这里的 create()，所以尺寸一定生效。
     *
     * 按钮样式用 decor.post 在窗口真正显示后再套，不覆盖 setOnShowListener，
     * 因此调用方原有的按钮点击拦截逻辑不受影响。
     */
    public static final class Builder extends com.google.android.material.dialog.MaterialAlertDialogBuilder {

        public Builder(Context ctx) {
            super(wrap(ctx));
        }

        @Override
        public androidx.appcompat.app.AlertDialog create() {
            androidx.appcompat.app.AlertDialog dialog = super.create();
            applyWindowBackground(dialog);
            applyDialogSize(dialog.getWindow());
            applyButtonStyle(dialog);
            applyListItemStyle(dialog);
            applyTitleStyle(dialog);
            return dialog;
        }
    }

    /**
     * 强制把「当前风格的边框背景」设回窗口。
     * MaterialAlertDialogBuilder 会用自建的 MaterialShapeDrawable（纯 surface 填充、无描边）
     * 覆盖主题里的 android:windowBackground，导致 5 种风格的 stroke 边框全部丢失。
     * 在 create() 后重新设置，边框才会真正绘制（与 HkDialogs 的做法一致）。
     */
    private static void applyWindowBackground(@Nullable androidx.appcompat.app.AlertDialog dialog) {
        if (dialog == null || dialog.getWindow() == null) return;
        if (isCustom()) {
            // 自定义档：直接构造带边框的 GradientDrawable（资源 ID 无法表达自定义色）
            int bg = Setting.getDialogCustomBg();
            int border = Setting.getDialogCustomBorder();
            if (bg == -1) bg = isCustomLight() ? 0xFFFFFFFF : 0xFF1A1D24;
            if (border == -1) border = isCustomLight() ? 0xFFC9CFDA : 0xFF4A9EFF;
            android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
            gd.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
            gd.setColor(bg);
            int density = Math.max(1, Math.round(dialog.getContext().getResources().getDisplayMetrics().density));
            gd.setCornerRadius(20f * density);
            // 外层大卡片统一 1.5dp（内部胶囊单独 1.0dp，见 ChipThemeHelper.applyDialog）
            gd.setStroke(Math.max(1, Math.round(1.5f * density)), border);
            dialog.getWindow().setBackgroundDrawable(gd);
            return;
        }
        int res = dialogBackgroundRes();
        if (res != 0) dialog.getWindow().setBackgroundDrawableResource(res);
    }

    /**
     * 站点弹窗（SiteDialog / tv_dialog_site.xml）专用背景：内容文字全部是白字，
     * 背景必须跟随弹窗风格且保证「深底白字」可读。
     * 暗色风格用各自风格底（与 dialogBackgroundRes() 一致）；
     * 浅色风格（White/iOS/Original）不能直接用白底 —— 会白底白字，
     * 改用各自风格的深色输入框底（bg_dialog_input_* 系列，同为深色）。
     */
    public static int siteDialogBackgroundRes() {
        // 站点弹窗内容固定白字：暗色风格用各自风格深色底，浅色风格（1/3/5）
        // 统一用深色底 shape_site_dialog_bg（#F21A1D24），保证可读且不突兀。
        switch (Setting.getDialogStyle()) {
            case STYLE_WHITE:
            case STYLE_ORIGINAL:
                return R.drawable.shape_site_dialog_bg;
            case STYLE_NEON: return R.drawable.bg_dialog_input_neon;
            case STYLE_FROST: return R.drawable.bg_dialog_frost;
            case STYLE_VIOLET: return R.drawable.bg_dialog_violet;
            case STYLE_MINT: return R.drawable.bg_dialog_input_amoled;
            default: return R.drawable.dialog_glass_dark;
        }
    }
    /** 当前风格对应的弹窗边框背景（带 stroke）；0 = 不设置（原始风格） */
    static int dialogBackgroundRes() {
        switch (Setting.getDialogStyle()) {
            case STYLE_WHITE: return R.drawable.bg_dialog_white;
            case STYLE_NEON: return R.drawable.bg_dialog_neon;
            case STYLE_ORIGINAL: return R.drawable.bg_dialog_original;
            case STYLE_FROST: return R.drawable.bg_dialog_frost;
            case STYLE_VIOLET: return R.drawable.bg_dialog_violet;
            case STYLE_MINT: return R.drawable.bg_dialog_mint_border;
            default: return R.drawable.bg_dialog_ios;
        }
    }

    /**
     * 给 Material 弹窗的三个按钮（positive/negative/neutral）套统一边框与点击态。
     *
     * 只在 create() 之后、窗口显示前调用，并且只处理「本 App 弹窗」——
     * HK 小程序的弹窗走自己的裸 Dialog，不经过 MaterialAlertDialogBuilder，
     * 所以这里的改动不会碰到 HK。
     *
     * 用 MaterialButton 原生 strokeColor / strokeWidth 而不是换背景 drawable：
     * 原生描边会保留 Material 自带的按下涟漪与文字变色，观感比自绘背景更自然。
     */
    /**
     * 给 AlertDialog 的列表 item（singleChoiceItems / multiChoiceItems / setAdapter）强制着色。
     * 系统 AlertDialog 的列表 item 用内置布局，主题里的 textColorAlertDialogListItem 经常不生效，
     * 这里直接遍历 ListView 的 children 并强制设置 textColor。
     */
    private static void applyListItemStyle(androidx.appcompat.app.AlertDialog dialog) {
        if (dialog == null || dialog.getWindow() == null) return;
        dialog.getWindow().getDecorView().post(() -> {
            try {
                android.widget.ListView listView = dialog.getListView();
                if (listView == null) return;
                int textColor = isLightStyle() ? lightTextColor() : primaryText(dialog.getContext());
                for (int i = 0; i < listView.getChildCount(); i++) {
                    View child = listView.getChildAt(i);
                    if (child instanceof android.widget.TextView) {
                        ((android.widget.TextView) child).setTextColor(textColor);
                    } else if (child instanceof android.widget.CheckedTextView) {
                        ((android.widget.CheckedTextView) child).setTextColor(textColor);
                    } else if (child instanceof android.view.ViewGroup) {
                        // 有些 item 是 FrameLayout 包裹的
                        for (int j = 0; j < ((android.view.ViewGroup) child).getChildCount(); j++) {
                            View inner = ((android.view.ViewGroup) child).getChildAt(j);
                            if (inner instanceof android.widget.TextView) {
                                ((android.widget.TextView) inner).setTextColor(textColor);
                            }
                        }
                    }
                }
            } catch (Exception ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        });
    }

    /**
     * 强制标题/正文字色跟随弹窗风格语义色。
     * Material 默认标题样式在浅色风格（纯白 Material）下会解析到外层暗色主题的浅色字，
     * 出现「白底白字」；这里在窗口布局完成后按 dialogTextPrimary / dialogTextSecondary 直接着色。
     */
    private static void applyTitleStyle(androidx.appcompat.app.AlertDialog dialog) {
        if (dialog == null || dialog.getWindow() == null) return;
        dialog.getWindow().getDecorView().post(() -> {
            try {
                android.widget.TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                if (title == null) title = dialog.findViewById(com.google.android.material.R.id.alertTitle);
                if (title != null) title.setTextColor(isLightStyle() ? lightTextColor() : primaryText(title.getContext()));
                android.widget.TextView message = dialog.findViewById(android.R.id.message);
                if (message != null) message.setTextColor(isLightStyle() ? 0xFF5F6368 : secondaryText(message.getContext()));
            } catch (Exception ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        });
    }
    private static void applyButtonStyle(androidx.appcompat.app.AlertDialog dialog) {
        if (dialog == null || dialog.getWindow() == null) return;
        Window window = dialog.getWindow();
        window.getDecorView().post(() -> {
            try {
                styleButton(dialog, android.R.id.button1, true);
                styleButton(dialog, android.R.id.button2, false);
                styleButton(dialog, android.R.id.button3, false);
            } catch (Exception ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        });
    }

    /**
     * @param primary true=主按钮（强调色边框+强调色字），false=次按钮（主字色边框+主字色字）
     */
    private static void styleButton(androidx.appcompat.app.AlertDialog dialog, int id, boolean primary) {
        // 原始风格：完全保留系统 MaterialAlertDialog 的原生文字按钮（无边框），不做任何覆盖
        if (Setting.getDialogStyle() == STYLE_ORIGINAL) return;
        View v = dialog.findViewById(id);
        if (!(v instanceof TextView)) return;
        TextView button = (TextView) v;
        if (button.getVisibility() != View.VISIBLE) return;
        Context c = button.getContext();
        int accent = primary ? accent(c) : primaryText(c);
        int strokePx = Math.max(1, dp(c, 1) / 2 + 1);

        if (button instanceof com.google.android.material.button.MaterialButton) {
            com.google.android.material.button.MaterialButton mb = (com.google.android.material.button.MaterialButton) button;
            mb.setStrokeWidth(strokePx);
            mb.setStrokeColor(ColorStateList.valueOf(accent));
            mb.setCornerRadius(dp(c, 18));
            mb.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
            mb.setTextColor(new ColorStateList(
                    new int[][]{{android.R.attr.state_pressed}, {}},
                    new int[]{isLight(accent) ? 0xFF171310 : 0xFFFFFFFF, accent}));
        } else {
            try {
                Drawable bg = ContextCompat.getDrawable(c, btnStyleRes());
                if (bg != null) button.setBackground(bg.mutate());
            } catch (Exception ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            button.setTextColor(accent);
        }
        // 霓虹风格：按下时文字也变渐变
        NeonButtonStyler.apply(button);
    }

    /** 统一 App 内弹窗尺寸：居中窄卡片，不铺满全屏（给自绘 Dialog 手工调用） */
    public static void applyDialogSize(@Nullable Window window) {
        if (window == null) return;
        android.util.DisplayMetrics dm = window.getContext().getResources().getDisplayMetrics();
        int maxW = com.fongmi.android.tv.utils.ResUtil.dp2px(480);
        int w = Math.min(Math.round(dm.widthPixels * 0.88f), maxW);
        int maxH = Math.round(dm.heightPixels * 0.8f);
        android.view.View decor = window.getDecorView();
        window.setLayout(w, WindowManager.LayoutParams.WRAP_CONTENT);
        if (decor != null) {
            decor.post(() -> {
                int h = decor.getHeight();
                if (h > maxH) window.setLayout(w, maxH);
            });
        }
    }

    /**
     * 「列表类弹窗」统一尺寸（站点弹窗 / 源脚本弹窗 / 源码预览 共用同一套规则，
     * 保证这几个弹窗视觉上同宽同高）：
     *  宽 = max(min(屏宽 * (横屏0.5 / 竖屏0.92), 620dp), 320dp)
     *  高 = wrap_content，但封顶 屏高 * 0.62（超过则内部滚动，不顶状态栏）
     *
     * 只在这里改规则，三个弹窗一起变；不要在各自类里再写一套尺寸。
     */
    public static void applyListDialogSize(@Nullable Window window) {
        if (window == null) return;
        Context ctx = window.getContext();
        android.util.DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        boolean land = com.fongmi.android.tv.utils.ResUtil.isLand(ctx);
        int width = Math.min(Math.round(com.fongmi.android.tv.utils.ResUtil.getScreenWidth(ctx) * (land ? 0.5f : 0.92f)),
                com.fongmi.android.tv.utils.ResUtil.dp2px(620));
        int w = Math.max(width, com.fongmi.android.tv.utils.ResUtil.dp2px(320));
        WindowManager.LayoutParams lp = window.getAttributes();
        lp.width = w;
        lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
        lp.gravity = android.view.Gravity.CENTER;
        window.setAttributes(lp);
        window.setLayout(w, WindowManager.LayoutParams.WRAP_CONTENT);

        int maxH = Math.round(dm.heightPixels * 0.62f);
        android.view.View decor = window.getDecorView();
        if (decor != null) {
            decor.post(() -> {
                int h = decor.getHeight();
                if (h > maxH) window.setLayout(w, maxH);
            });
        }
    }

    /** 取当前弹窗主题下的语义色（Java 代码里替代 Color.parseColor） */
    /** 强制用当前弹窗风格主题解析，避免 Activity 主题（Theme.Splash 等）里没有语义色 */
    private static Context themed(Context ctx) {
        return new android.view.ContextThemeWrapper(ctx, getTheme());
    }

    /**
     * 语义色/资源缓存：同一个风格下同一 attr 的结果恒定。
     * 这些方法在列表 bind / 弹窗构建里调用非常密集，每次都 new ContextThemeWrapper 再解析主题
     * 会明显拖慢滚动，这里按「主题 style + attr」缓存一次即可。
     */
    private static final android.util.LongSparseArray<Integer> COLOR_CACHE = new android.util.LongSparseArray<>();
    private static final android.util.LongSparseArray<Integer> RES_CACHE = new android.util.LongSparseArray<>();

    private static long cacheKey(int style, int attr) {
        return ((long) style << 32) | (attr & 0xFFFFFFFFL);
    }

    @ColorInt public static int resolveColor(Context ctx, @AttrRes int attr) {
        long key = cacheKey(getTheme(), attr);
        synchronized (COLOR_CACHE) {
            Integer cached = COLOR_CACHE.get(key);
            if (cached != null) return cached;
        }
        TypedValue tv = new TypedValue();
        int color = 0xFF888888;
        if (themed(ctx).getTheme().resolveAttribute(attr, tv, true)) color = tv.data;
        synchronized (COLOR_CACHE) {
            COLOR_CACHE.put(key, color);
        }
        return color;
    }

    public static int resolveResId(Context ctx, @AttrRes int attr) {
        long key = cacheKey(getTheme(), attr);
        synchronized (RES_CACHE) {
            Integer cached = RES_CACHE.get(key);
            if (cached != null) return cached;
        }
        TypedValue tv = new TypedValue();
        int resId = 0;
        if (themed(ctx).getTheme().resolveAttribute(attr, tv, true)) resId = tv.resourceId;
        synchronized (RES_CACHE) {
            RES_CACHE.put(key, resId);
        }
        return resId;
    }

    /** 给自绘弹窗 inflate 布局用：返回带弹窗主题、且 ?attr 可解析的 Context */
    public static Context wrap(Context ctx) {
        // 弹窗主题只带 dialogXxx 语义色，colorOnSurface / colorSurface 等 Material 属性
        // 需要叠加 overlay 才能解析；否则布局里的 ?attr 会回退成浅色主题的深字，深色弹窗上看不见。
        return new android.view.ContextThemeWrapper(themed(ctx), getOverlay());
    }

    /**
     * 给弹窗内容 inflate 布局用：在 Activity 主题之上叠加当前风格的 overlay 主题。
     * Activity 的 Theme.App.Dialog* 只带 dialogXxx 语义色，没有 colorOnSurface /
     * colorOnSurfaceVariant 等 Material 颜色；不叠加 overlay 时这些 ?attr 会解析成黑色，
     * 深色弹窗上的文字/输入框提示就看不见了。
     */
    public static Context wrapOverlay(Context ctx) {
        return new android.view.ContextThemeWrapper(ctx, getOverlay());
    }

    @ColorInt public static int primaryText(Context c) {
        if (isCustom()) { int v = Setting.getDialogCustomText(); if (v != -1) return v; }
        return resolveColor(c, R.attr.dialogTextPrimary);
    }
    @ColorInt public static int surfaceColor(Context c) {
        if (isCustom()) { int v = Setting.getDialogCustomBg(); if (v != -1) return v; }
        return resolveColor(c, R.attr.dialogSurfaceColor);
    }
    @ColorInt public static int secondaryText(Context c) {
        if (isCustom()) { int v = Setting.getDialogCustomText(); if (v != -1) return withAlpha(v, 0.7f); }
        return resolveColor(c, R.attr.dialogTextSecondary);
    }
    @ColorInt public static int hintText(Context c) {
        if (isCustom()) { int v = Setting.getDialogCustomText(); if (v != -1) return withAlpha(v, 0.45f); }
        return resolveColor(c, R.attr.dialogTextHint);
    }
    @ColorInt public static int accent(Context c) {
        if (isCustom()) { int v = Setting.getDialogCustomAccent(); if (v != -1) return v;
            int b = Setting.getDialogCustomBorder(); if (b != -1) return b; }
        return resolveColor(c, R.attr.dialogAccent);
    }
    @ColorInt public static int divider(Context c) {
        if (isCustom()) { int v = Setting.getDialogCustomBorder(); if (v != -1) return withAlpha(v, 0.35f); }
        return resolveColor(c, R.attr.dialogDivider);
    }
    private static int withAlpha(int color, float mul) {
        return Color.argb(Math.round(Color.alpha(color) * mul),
                Color.red(color), Color.green(color), Color.blue(color));
    }

    public static int surfaceRes(Context c)              { return resolveResId(c, R.attr.dialogSurface); }
    public static int inputSurfaceRes(Context c)         { return resolveResId(c, R.attr.dialogInputSurface); }
    public static int cardSurfaceRes(Context c)          { return resolveResId(c, R.attr.dialogCardSurface); }

    /** 浅色面板风格：纯白(1) / iOS(3) / 原始(5)。这些风格下文字必须是深色。 */
    /** 基于当前弹窗真实 surface 色判断明暗（覆盖 IOS/Original 等浅色档，避免写死档位误判） */
    public static boolean isLightSurface(android.content.Context ctx) {
        return isLight(surfaceColor(ctx != null ? ctx : com.fongmi.android.tv.App.get()));
    }

    /** 自定义档明暗：直接读 Setting，绝不调 surfaceColor/resolveColor（否则 getTheme→isLightStyle 无限递归 StackOverflow）。未设背景按深色。 */
    private static boolean isCustomLight() {
        int v = Setting.getDialogCustomBg();
        return v != -1 && isLight(v);
    }

    public static boolean isLightStyle() {
        // 自定义档：直接判断，避开 surfaceColor→resolveColor→getTheme 递归
        if (isCustom()) return isCustomLight();
        // 内置档：surfaceColor()→resolveColor()→getTheme() 走内置分支，不再回到 isLightStyle，安全
        return isLight(surfaceColor(com.fongmi.android.tv.App.get()));
    }
    @ColorInt public static int lightTextColor() { return 0xFF101216; }

    public static boolean isLight(@ColorInt int color) {
        double lum = 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color);
        return lum > 160;
    }

    private static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }
}
