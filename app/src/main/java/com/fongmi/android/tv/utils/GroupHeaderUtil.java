package com.fongmi.android.tv.utils;

import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.fongmi.android.tv.setting.Setting;

/**
 * 统一设置分组标题颜色：默认白色，设置主题色后跟随主题色；
 * 直接删除每个页面最顶部的分组标题（不是隐藏，不留占位与额外留白）；
 * 同时收紧分组标题与紧随其后功能项之间的间距。
 */
public final class GroupHeaderUtil {

    public static final String TAG = "group_header";
    /** 设置页(主设置/fragment_setting.xml)用的另一套分组标题 tag，需与本工具统一字重字号。 */
    public static final String TAG_SECTION = "ios_section";
    private static final int ITEM_GAP_DP = 8;
    /** 兜底色：深色界面用白字，浅色界面用深字（原先固定纯白，浅色背景上会"看不见"）。 */
    private static final int DEFAULT_COLOR_DARK = 0xFFFFFFFF;
    private static final int DEFAULT_COLOR_LIGHT = 0xFF1C1C1E;

    private GroupHeaderUtil() {
    }

    public static void apply(View root) {
        View first = first(root);
        if (first != null) remove(first);
        // 用户要求：分组标题默认固定白色、小字号，不跟随主题色。
        applyColor(root, 0xFFFFFFFF);
    }

    /** 保留全部标题（不删第一个），仅统一着色/字号。用于需要显示所有分组的页面。 */
    public static void applyKeepAll(View root) {
        applyColor(root, 0xFFFFFFFF);
    }

    /**
     * 解析分组标题实际该用的颜色。
     * <p>Setting.getDynamicColor() 的返回值有三种语义，不能直接当颜色用：
     * -1 跟随系统 / 0 跟随壁纸（未取到）/ 具体 ARGB 色值。
     * 这里统一收敛为「真实颜色」：具体色值直接用；否则解析界面主题的 colorAccent；
     * 再取不到才退回默认色。</p>
     */
    private static int resolveThemeColor(View root) {
        int color = themeColor(root.getContext());
        if (color == 0) return defaultColor(root);
        return readable(color, root);
    }

    /**
     * 对外暴露的统一取色：主界面主题色（具体色值优先，-1/0 语义值则解析 colorAccent）。
     * 供 IosSettingsTheme 等其它分组标题机制复用，避免各写一套。
     *
     * @return 真实 ARGB 颜色；全部解析失败时返回 0
     */
    public static int themeColor(android.content.Context ctx) {
        int dynamic = 0;
        try {
            dynamic = Setting.getDynamicColor();
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        if (dynamic != 0 && dynamic != -1) return dynamic;
        int accent = 0;
        try {
            accent = accentOf(ctx);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        return accent;
    }

    /**
     * 主题色可读性保护：主题色与背景对比度太低时（如主题色选了纯黑 #000000），
     * 直接用会导致分组标题「看不见」。这里按亮度差兜底换成可读色。
     *
     * @return 可直接使用的前景色
     */
    private static int readable(int color, View root) {
        if (color == 0) return 0;
        try {
            boolean lightBg = isLightBackground(root.getContext());
            // 相对亮度（0~1），用整数近似避免浮点开销
            int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, b = color & 0xFF;
            int luma = (r * 299 + g * 587 + b * 114) / 1000;
            // 浅色背景上，过亮的字看不清；深色背景上，过暗的字看不清
            if (lightBg && luma > 220) return 0xFF1C1C1E;
            if (!lightBg && luma < 40) return 0xFFFFFFFF;
            return color;
        } catch (Throwable ignored) {
            return color;
        }
    }

    /** 取界面主题的 colorAccent（再退 colorPrimary）。 */
    private static int accentOf(android.content.Context ctx) {
        android.util.TypedValue tv = new android.util.TypedValue();
        int[] attrs = {android.R.attr.colorAccent, androidx.appcompat.R.attr.colorPrimary, android.R.attr.colorPrimary};
        for (int attr : attrs) {
            try {
                if (!ctx.getTheme().resolveAttribute(attr, tv, true)) continue;
                if (tv.type >= android.util.TypedValue.TYPE_FIRST_COLOR_INT
                        && tv.type <= android.util.TypedValue.TYPE_LAST_COLOR_INT) {
                    if (tv.data != 0 && tv.data != -1) return tv.data;
                } else if (tv.resourceId != 0) {
                    int c = androidx.core.content.ContextCompat.getColor(ctx, tv.resourceId);
                    if (c != 0 && c != -1) return c;
                }
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        }
        return 0;
    }

    private static View first(View view) {
        if (view instanceof TextView text && TAG.equals(text.getTag())) return text;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = first(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void remove(View header) {
        if (header.getParent() instanceof ViewGroup group) group.removeView(header);
    }

    /** 按界面明暗选兜底色。 */
    private static int defaultColor(View root) {
        try {
            return isLightBackground(root.getContext()) ? DEFAULT_COLOR_LIGHT : DEFAULT_COLOR_DARK;
        } catch (Throwable ignored) {
            return DEFAULT_COLOR_DARK;
        }
    }

    /** 判断界面是否浅色底（读 theme 的 windowBackground 亮度近似判断）。 */
    private static boolean isLightBackground(android.content.Context ctx) {
        try {
            int night = ctx.getResources().getConfiguration().uiMode
                    & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
            return night != android.content.res.Configuration.UI_MODE_NIGHT_YES;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void applyColor(View view, int color) {
        if (view instanceof TextView text) {
            Object tag = text.getTag();
            // 两套 tag 分别存在于不同布局：group_header（播放/弹幕/字幕/外观/AI/增强）
            // 与 ios_section（主设置页）。原先前者 14sp 常规、后者 13sp 加粗，
            // 同一屏里「网络与存储」比「播放行为」粗，观感不一致。
            // 这里统一为：14sp + 常规字重，不再加粗。
            if (TAG.equals(tag) || TAG_SECTION.equals(tag)) {
                text.setTextColor(color);
                text.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f);
                // 注意：不能写 setTypeface(getTypeface(), NORMAL)。
                // XML textStyle="bold" 会让 getTypeface() 返回 Bold 字体对象，
                // Typeface.create(bold, NORMAL) 在多数 ROM 上仍返回 Bold，
                // 导致「统一为常规字重」实际不生效（网络与存储依旧偏粗）。
                text.setTypeface(null, android.graphics.Typeface.NORMAL);
                tighten(text);
            }
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) applyColor(group.getChildAt(i), color);
        }
    }

    private static void tighten(View header) {
        if (!(header.getParent() instanceof ViewGroup group)) return;
        int index = group.indexOfChild(header);
        if (index < 0 || index + 1 >= group.getChildCount()) return;
        View next = group.getChildAt(index + 1);
        if (!(next.getLayoutParams() instanceof LinearLayout.LayoutParams params)) return;
        int gap = (int) (ITEM_GAP_DP * next.getResources().getDisplayMetrics().density);
        if (params.topMargin > gap) {
            params.topMargin = gap;
            next.setLayoutParams(params);
        }
    }
}
