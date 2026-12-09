package com.fongmi.android.tv.ui.dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import com.fongmi.android.tv.setting.Setting;
/**
 * 统一「非弹窗胶囊」主题入口：背景风格 / 原始弧度 / 内边距 / 选中态联动 / 超长滚动。
 *  - 弧度与内边距保持与原版 XML drawable 完全一致，不因换背景而走样；
 *  - 选中态用 activated（背景加浓 + 描边/文字跟随弹窗强调色），marquee 用 selected；
 *  - 文字超长一律跑马灯滚动，滚动开关由 select() 控制。
 */
public final class ChipThemeHelper {
    public static final int STYLE_DARK = 0;
    public static final int STYLE_GLASS = 1;
    /** 跟随弹窗风格：浅色弹窗用白磨砂，深色弹窗用半透明深灰黑，由弹窗明暗自动决定 */
    public static final int STYLE_FOLLOW = 2;
    // ── 新增胶囊背景档位（固定色值，不依赖运行时主题，保证各页面取色一致）──
    public static final int STYLE_SOLID_DARK = 3;   // 实心深灰黑
    public static final int STYLE_SOLID_WHITE = 4;  // 纯白实心
    public static final int STYLE_BLUE_GLASS = 5;   // 蓝色玻璃
    public static final int STYLE_MINIMAL = 6;      // 极简描边（透明底）
    /** 自定义颜色档：用户用调色盘自选背景色/文字色 */
    public static final int STYLE_CUSTOM = 7;
    /** 极光玻璃：半透明白底 + 亮描边 + 品红渐变选中（设计稿方案 A，推荐） */
    public static final int STYLE_AURORA = 8;
    /** 深色沉稳：浅色常态 + 深蓝实底选中 + 品红描边（设计稿方案 C） */
    public static final int STYLE_DEEP = 9;
    /** 浅色磨砂：浅色磨砂常态 + 更浓磨砂选中 + 品红描边（设计稿方案 D） */
    public static final int STYLE_FROST = 10;
    /** 渐变融壁：半透明渐变常态 + 品红渐变选中（设计稿方案 E） */
    public static final int STYLE_GRADIENT = 11;
    /** 胶囊背景档位总数，选择器据此遍历 */
    public static final int STYLE_COUNT = 12;
    /** 胶囊内边距按弧度档位（与原版 drawable 的 <padding> 一致） */
    private static final int[] PADDING_28 = {14, 8};   // selector_chip_glass / shape_item_round
    private static final int[] PADDING_16 = {14, 8};   // selector_detail_chip_glass
    private static final int[] PADDING_8  = {8, 8};    // shape_search_hot_word
    private static final int[] PADDING_FILTER = {12, 8}; // shape_accent 筛选胶囊
    private static final int TEXT_NORMAL = 0xFFFFFFFF;
    private static final int TEXT_DARK = 0xFF101216;
    /** 胶囊文字色必须跟随自身底色：浅底用深色字，深底用白字。 */
    /** 带 Context 的文字色：跟随档直接用弹窗主文字色（不再黑白二选一） */
    public static int textNormal(Context ctx) {
        if (getStyle() == STYLE_FOLLOW && ctx != null) return DialogThemeHelper.primaryText(ctx);
        return textNormal();
    }

    public static int textNormal() {
        if (getStyle() == STYLE_FOLLOW) return DialogThemeHelper.primaryText(com.fongmi.android.tv.App.get());
        int style = getStyle();
        int customText = com.fongmi.android.tv.setting.Setting.getChipStyleColor(style, "text");
        if (customText != -1) return customText;
        if (style == STYLE_CUSTOM) {
            int custom = com.fongmi.android.tv.setting.Setting.getChipCustomText();
            if (custom != -1) return custom;
        }
        if (style == STYLE_AURORA) return AURORA_TEXT;
        if (style == STYLE_DEEP) return DEEP_TEXT;
        if (style == STYLE_FROST) return FROST_TEXT;
        if (style == STYLE_GRADIENT) return GRAD_TEXT;
        return chipIsLight() ? TEXT_DARK : TEXT_NORMAL;
    }
    /** 详情卡片与线路胶囊同源：同一底色 + 同一描边，保证「胶囊背景」设置同时控制两者。 */
    /** 胶囊底色：跟随档返回当前弹窗风格的实际背景色（9 种风格各不同），其余档固定色。 */
    public static int cardColor() {
        return cardColor(com.fongmi.android.tv.App.get());
    }
    /** 带 Context 的版本：STYLE_FOLLOW 时用当前弹窗风格背景色，无 Context 时回退明暗二值。 */
    public static int cardColor(Context ctx) {
        int style = getStyle();
        // 任何档位都允许自定义背景色：优先读用户覆盖值
        int custom = com.fongmi.android.tv.setting.Setting.getChipStyleColor(style, "bg");
        if (custom != -1) return custom;
        switch (style) {
            case STYLE_SOLID_DARK: return SOLID_DARK_BG;
            case STYLE_SOLID_WHITE: return SOLID_WHITE_BG;
            case STYLE_BLUE_GLASS: return BLUE_GLASS_BG;
            case STYLE_MINIMAL: return MINIMAL_BG;
            case STYLE_CUSTOM: return customBg();
            case STYLE_AURORA: return AURORA_BG;
            case STYLE_DEEP: return DEEP_BG;
            case STYLE_FROST: return FROST_BG;
            case STYLE_GRADIENT: return GRAD_BG;
            case STYLE_FOLLOW:
                if (ctx != null) return DialogThemeHelper.surfaceColor(ctx);
                return chipIsLight() ? GLASS_NORMAL : DARK_NORMAL;
            default: return chipIsLight() ? GLASS_NORMAL : DARK_NORMAL;
        }
    }
    /** 胶囊描边：跟随档用当前弹窗强调色，其余档固定色。 */
    public static int cardStroke() {
        return cardStroke(com.fongmi.android.tv.App.get());
    }
    public static int cardStroke(Context ctx) {
        int style = getStyle();
        int custom = com.fongmi.android.tv.setting.Setting.getChipStyleColor(style, "stroke");
        if (custom != -1) return custom;
        switch (style) {
            case STYLE_SOLID_DARK: return SOLID_DARK_STROKE;
            case STYLE_SOLID_WHITE: return SOLID_WHITE_STROKE;
            case STYLE_BLUE_GLASS: return BLUE_GLASS_STROKE;
            case STYLE_MINIMAL: return MINIMAL_STROKE;
            case STYLE_CUSTOM: return customStroke();
            case STYLE_AURORA: return AURORA_STROKE;
            case STYLE_DEEP: return 0x00000000;
            case STYLE_FROST: return FROST_STROKE;
            case STYLE_GRADIENT: return GRAD_STROKE;
            case STYLE_FOLLOW:
                if (ctx != null) return DialogThemeHelper.accent(ctx);
                return chipIsLight() ? GLASS_STROKE_NORMAL : DARK_STROKE_NORMAL;
            default: return chipIsLight() ? GLASS_STROKE_NORMAL : DARK_STROKE_NORMAL;
        }
    }
    /** 胶囊底色明暗：浅底档(白磨砂/纯白)用深字，其余深底档用白字；跟随档位按弹窗明暗决定。 */
    /** 对外暴露：当前胶囊背景档是否为浅底（供 IosSettingsTheme 等复用，保持全档位口径一致）。 */
    public static boolean isChipLight() { return chipIsLight(); }

    /**
     * 解析「普通文字色」：自定义档且设了自定义文字色时优先用它（可按 alphaMul 调透明度），
     * 否则回退到调用方给的明暗配色。供设置页/功能页/底栏等所有文字路径统一调用，
     * 保证自定义文字色真正贯穿全局，而不是只在详情页胶囊生效。
     */
    public static int customTextOr(int fallback, float alphaMul) {
        if (getStyle() == STYLE_CUSTOM) {
            int c = com.fongmi.android.tv.setting.Setting.getChipCustomText();
            if (c != -1) {
                if (alphaMul >= 1f) return c;
                return Color.argb(Math.round(Color.alpha(c) * alphaMul),
                        Color.red(c), Color.green(c), Color.blue(c));
            }
        }
        return fallback;
    }

    private static boolean chipIsLight() {
        int style = getStyle();
        switch (style) {
            case STYLE_GLASS:
            case STYLE_SOLID_WHITE:
            case STYLE_FROST:
            case STYLE_GRADIENT:
            case STYLE_AURORA:  // 白浅磨砂底，深字
                return true;
            case STYLE_DEEP:
                return false;
            case STYLE_DARK:
            case STYLE_SOLID_DARK:
            case STYLE_BLUE_GLASS:
            case STYLE_MINIMAL:
                return false;
            case STYLE_CUSTOM:
                return isLight(customBg());
            case STYLE_FOLLOW:
                return DialogThemeHelper.isLightSurface(com.fongmi.android.tv.App.get());
            default:
                return DialogThemeHelper.isLightStyle();
        }
    }
    private static final int DARK_NORMAL = 0xF022262F;
    private static final int DARK_STROKE_NORMAL = 0x26FFFFFF;
    private static final int GLASS_NORMAL = 0x40FFFFFF;
    private static final int GLASS_SELECTED = 0xB3FFFFFF;
    private static final int GLASS_STROKE_NORMAL = 0x26FFFFFF;
    // 新增档位配色：底色 / 描边（文字深浅由 chipIsLight 决定）
    private static final int SOLID_DARK_BG = 0xFF2A2E37;
    private static final int SOLID_DARK_STROKE = 0x50FFFFFF;
    private static final int SOLID_WHITE_BG = 0xFFFFFFFF;
    private static final int SOLID_WHITE_STROKE = 0xFFD8DCE4;
    private static final int BLUE_GLASS_BG = 0x404A9EFF;
    private static final int BLUE_GLASS_STROKE = 0x804A9EFF;
    private static final int MINIMAL_BG = 0x00000000;
    private static final int MINIMAL_STROKE = 0x70FFFFFF;
    // ── 简洁协调配色：统一低饱和蓝色主色，去掉品红/糖果色，选中态同色系更深 ──
    // 极光玻璃：柔和雾霾蓝 + 亮蓝描边 + 深蓝字，选中=深蓝实底
    private static final int AURORA_BG = 0xFFF2F7FD;
    private static final int AURORA_STROKE = 0x60B0D4FF;
    private static final int AURORA_ACCENT = 0xFF2979FF;
    private static final int AURORA_TEXT = 0xFF1A3A6B;
    private static final int AURORA_SEL_BG = 0xFF2979FF;  // 蓝色填充（与预览一致）
    // 深色沉稳：石板蓝 + 同色描边 + 白字，选中=更深石板
    private static final int DEEP_BG = 0xFF3F536E;
    private static final int DEEP_TEXT = 0xFFFFFFFF;
    private static final int DEEP_SEL_BG = 0xFF2A3B52;
    // 浅色磨砂：暖灰白 + 暖灰描边 + 深棕灰字，选中=暖棕灰实底白字
    private static final int FROST_BG = 0xD9E8E2D5;
    private static final int FROST_STROKE = 0xFFCDC3AE;
    private static final int FROST_TEXT = 0xFF4A4136;
    private static final int FROST_SEL_BG = 0xFF8A7D68;
    // 渐变融壁：淡雅紫 + 柔紫描边 + 深紫字，选中=同色系深紫
    private static final int GRAD_BG = 0xD0A99BC9;
    private static final int GRAD_STROKE = 0xFFC7BADD;
    private static final int GRAD_TEXT = 0xFF2E2542;
    private static final int GRAD_SEL_A = 0xFF7E6BA8;
    private static final int GRAD_SEL_B = 0xFF6E5B98;
    // ── 弹窗「内部」胶囊专用：面板是纯黑/纯白，半透明玻璃色会与面板同化，
    //    因此这里用不透明的实心底 + 明显描边，保证在纯色面板上也能看清胶囊边界。
    //    这些常量只被 applyDialog() 使用，主界面线路胶囊仍用上面的 GLASS_/DARK_ 玻璃色。
    private static final int DIALOG_CHIP_DARK_BG = 0xFF262A33;      // 深面板：实心深灰（比 #0A0A0A 亮一档）
    private static final int DIALOG_CHIP_DARK_STROKE = 0xFF4A5561;  // 深面板：中灰描边，轮廓清晰
    private static final int DIALOG_CHIP_LIGHT_BG = 0xFFF2F3F6;     // 浅面板：实心浅灰（比 #FFFFFF 深一档）
    private static final int DIALOG_CHIP_LIGHT_STROKE = 0xFFC4CAD4;  // 浅面板：中灰描边，轮廓清晰

    private static final int NAV_DARK = 0xE614181F;
    private static final int NAV_DARK_STROKE = 0x33FFFFFF;
    private static final int NAV_LIGHT = 0xE6FFFFFF;
    private static final int NAV_LIGHT_STROKE = 0x2E000000;
    private ChipThemeHelper() {}
    /** 自定义胶囊背景色；未设置(-1)时回退默认深灰。 */
    private static int customBg() {
        int c = Setting.getChipCustomBg();
        return c == -1 ? 0xFF2A2E37 : c;
    }
    /** 自定义描边：从背景色派生一个略微提亮/加深的对比描边。 */
    private static int customStroke() {
        int bg = customBg();
        boolean light = isLight(bg);
        return light ? 0x33000000 : 0x50FFFFFF;
    }

    public static int getStyle() { return Setting.getChipStyle(); }
    public static String nameOf(int style) {
        switch (style) {
            case STYLE_GLASS: return "白色磨砂玻璃";
            case STYLE_FOLLOW: return "跟随弹窗风格";
            case STYLE_SOLID_DARK: return "实心深灰黑";
            case STYLE_SOLID_WHITE: return "纯白实心";
            case STYLE_BLUE_GLASS: return "蓝色玻璃";
            case STYLE_MINIMAL: return "极简描边";
            case STYLE_CUSTOM: return "自定义";
            case STYLE_AURORA: return "蓝色磨砂";
            case STYLE_DEEP: return "深色沉稳";
            case STYLE_FROST: return "磨砂玻璃";
            case STYLE_GRADIENT: return "渐变融壁";
            case STYLE_DARK: return "深灰磨砂";
            default: return "深灰磨砂";
        }
    }
    /** 按原版弧度档位取内边距 */
    private static int[] paddingFor(float radiusDp) {
        if (radiusDp >= 28f) return PADDING_28;
        if (radiusDp >= 17f) return PADDING_16;
        if (radiusDp >= 9f)  return PADDING_FILTER;
        return PADDING_8;
    }
    /** 生成胶囊背景（含 activated/聚焦描边），半径 dp。
     *  底色/描边统一走 chipIsLight()，与详情页卡片(cardColor/cardStroke)完全同源，
     *  跟随档位时由弹窗明暗自动决定，不再固定回退深色。 */
    public static GradientDrawable background(Context ctx, float radiusDp) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        float density = ctx.getResources().getDisplayMetrics().density;
        bg.setCornerRadius(radiusDp * density);
        bg.setColor(cardColor(ctx));
        bg.setStroke(Math.round(1 * density), cardStroke(ctx));
        return bg;
    }


    /** 功能页行项（增强功能/个性功能/实验室等）统一走同一套胶囊背景：
     *  与详情页卡片同底色同描边，ripple 保留点击反馈。XML 里给行项打 android:tag="chip_row" 即可。 */
    /**
     * 行项背景识别：标准 chip_row，以及设置页的 chip_row_ios 前缀变体。
     * ios 变体由 IosSettingsTheme 负责配色，这里只做背景直角化 + ripple。
     */
    private static boolean isRowTag(Object tag) {
        if (!(tag instanceof String)) return false;
        String t = (String) tag;
        return "chip_row".equals(t) || t.startsWith("chip_row_ios");
    }

    /**
     * 行项统一入口：相邻 chip_row 自动并组成一张紧凑分组卡。
     *  - 同一父容器内连续的 chip_row 视为同组：行间距清零、首行留上圆角、
     *    末行留下圆角、中间行直角（iOS 嵌套表格「外圆内直」）；
     *  - 被非行视图（分组标题、其他控件）隔断即分组；
     *  - ios 前缀变体始终保持直角（外层另有圆角卡）。
     */
    public static void applyRows(View root, float radiusDp) {
        if (root == null) return;
        if (isRowTag(root.getTag())) {
            makeRow(root, radiusDp, true, true, false);
        } else if (root instanceof ViewGroup) {
            // 只对直接子项分组（相邻行并组），再递归下层容器查找其他分组。
            // 关键：按「当前可见」的行来分组 —— 有些行 XML 里默认 visibility=gone，
            // 运行到后来又变可见（如弹幕接口/自动加载/爬虫优先），若把 gone 行也算进分组，
            // 可见的末行会被误判成「中间行」拿不到下圆角，整组外框就没有圆弧（直角 bug）。
            ViewGroup g = (ViewGroup) root;
            int runStart = -1;
            for (int i = 0; i <= g.getChildCount(); i++) {
                boolean isRow = i < g.getChildCount() && isRowTag(g.getChildAt(i).getTag());
                if (isRow && runStart < 0) {
                    runStart = i;
                } else if (!isRow) {
                    if (runStart >= 0) {
                        applyRun(g, runStart, i - 1, radiusDp);
                        runStart = -1;
                    }
                    // 非行子项（分组标题、其他控件）递归查找其中嵌套的行组
                    if (i < g.getChildCount()) applyRows(g.getChildAt(i), radiusDp);
                }
            }
        }
    }

    /** 该行当前是否参与圆角分组：gone 的行不占位，不能影响首/末行判定 */
    private static boolean isRowActive(View v) {
        return isRowTag(v.getTag()) && v.getVisibility() != View.GONE;
    }

    /** 同组行：非首行清零 topMargin（紧凑），按位置给圆角；行间加底部分隔线 */
    private static void applyRun(ViewGroup g, int start, int end, float radiusDp) {
        // 先收集本组里实际可见的行下标，首/末行只按可见行走，避免 gone 行偷走下圆角
        java.util.List<Integer> actives = new java.util.ArrayList<>();
        for (int i = start; i <= end; i++) {
            if (isRowActive(g.getChildAt(i))) actives.add(i);
        }
        if (actives.isEmpty()) return;
        int firstIdx = actives.get(0);
        int lastIdx = actives.get(actives.size() - 1);
        for (int k = 0; k < actives.size(); k++) {
            int i = actives.get(k);
            View child = g.getChildAt(i);
            boolean first = i == firstIdx;
            boolean last = i == lastIdx;
            if (!first) {
                ViewGroup.LayoutParams lp = child.getLayoutParams();
                if (lp instanceof android.widget.LinearLayout.LayoutParams) {
                    android.widget.LinearLayout.LayoutParams l = (android.widget.LinearLayout.LayoutParams) lp;
                    if (l.topMargin > 0) {
                        l.topMargin = 0;
                        child.setLayoutParams(l);
                    }
                }
            }
            makeRow(child, radiusDp, first, last, !last);
        }
    }



    /** 行内第二个及之后的文字（value 列）降级为次要样式：14sp + 浅灰白，与设置页 value 一致 */
    private static void applyRowTextStyle(View view) {
        if (!(view instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) view;
        int found = 0;
        for (int i = 0; i < g.getChildCount(); i++) {
            if (!(g.getChildAt(i) instanceof android.widget.TextView)) continue;
            android.widget.TextView t = (android.widget.TextView) g.getChildAt(i);
            boolean lb = isLightOnWhite(cardColor(view.getContext()));
            if (found == 0) {
                t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16f);
                t.setTextColor(customTextOr(lb ? 0xFF1C1C1E : 0xFFFFFFFF, 1f));
            } else {
                t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f);
                t.setTextColor(customTextOr(lb ? 0x991C1C1E : 0xB3EBEBF5, 1f));
            }
            found++;
        }
    }

    private static void makeRow(View view, float radiusDp, boolean first, boolean last, boolean separated) {
        float density = view.getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        Object tag = view.getTag();
        // 分组行：普通 chip_row 首行上圆角、末行下圆角、中间直角；
        // ios 前缀变体（设置页内部行）背景透明——外框 ios_card 负责 14dp 圆角与底色，
        // 内部行只保留分隔线；若内部行画同色矩形，会把外框圆角填成直角。
        float r = radiusDp * density;
        boolean iosRow = tag instanceof String && ((String) tag).startsWith("chip_row_ios");
        int rowColor = iosRow ? android.graphics.Color.TRANSPARENT : cardColor(view.getContext());
        float tl = (!iosRow && first) ? r : 0f, tr = (!iosRow && first) ? r : 0f;
        float bl = (!iosRow && last) ? r : 0f, br = (!iosRow && last) ? r : 0f;
        bg.setCornerRadii(new float[]{tl, tl, tr, tr, br, br, bl, bl});
        bg.setColor(rowColor);
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22FFFFFF), bg, null));
        // 行间分隔线：非末行在行底部叠加 1px 浅色线（iOS 表格行分隔），高度布局前未知用 bottomInset 方式
        if (separated) {
            int div = chipIsLight() ? 0x22000000 : 0x44FFFFFF;
            // 左右 inset 一致，分隔线与文字内边距对齐
            int side = Math.round(16 * density);
            // 底层背景重新构建带圆角的 drawable，避免 LayerDrawable 遮盖圆角
            GradientDrawable base = new GradientDrawable();
            base.setShape(GradientDrawable.RECTANGLE);
            // 复用外层已算好的圆角变量，避免重复声明
            base.setCornerRadii(new float[]{tl, tl, tr, tr, br, br, bl, bl});
            base.setColor(rowColor);
            // 参数顺序：left, top, right, bottom —— 只做左右缩进，上下留 0
            android.graphics.drawable.InsetDrawable inset = new android.graphics.drawable.InsetDrawable(
                    new android.graphics.drawable.ColorDrawable(div), side, 0, side, 0);
            android.graphics.drawable.LayerDrawable layer = new android.graphics.drawable.LayerDrawable(
                    new android.graphics.drawable.Drawable[]{base, inset});
            layer.setLayerHeight(1, Math.max(1, Math.round(density)));
            layer.setLayerGravity(1, android.view.Gravity.BOTTOM);
            view.setBackground(layer);
        }
        // 统一行内边距与文字规格，与设置页 iOS 行一致：左右 16dp、上下 8dp
        view.setPadding(Math.round(16 * density), Math.round(8 * density),
                Math.round(16 * density), Math.round(8 * density));
        // 非首个文字（value 列）缩为次要样式：14sp + 浅灰，与设置页 value 一致
        applyRowTextStyleRecursive(view, 0, new int[1]);
    }
    /** 递归给行内文字上色（含嵌套 LinearLayout）：按 TextView 出现顺序分主/次，浅底深字 / 深底白字。 */
    private static void applyRowTextStyleRecursive(View v, int depth, int[] counter) {
        if (depth > 4) return;
        if (v instanceof android.widget.TextView) {
            android.widget.TextView t = (android.widget.TextView) v;
            int idx = counter[0]++;
            // ★ 文字色必须跟随「该行实际渲染的背景色」而不是全局 chipIsLight()：
            //   行背景由 cardColor(ctx) 决定（可能是用户自定义色/半透明色），
            //   半透明色合成到白底后才能正确判断明暗，否则浅底会拿到白字看不清。
            boolean rowLight = isLightOnWhite(cardColor(v.getContext()));
            t.setTextColor(idx == 0
                    ? (rowLight ? 0xFF1C1C1E : 0xFFFFFFFF)
                    : (rowLight ? 0xB31C1C1E : 0xB3EBEBF5));
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) applyRowTextStyleRecursive(g.getChildAt(i), depth + 1, counter);
        }
    }
    /** 行项内部文字跟随胶囊底色：浅底用深字、深底用白字，最多下钻两层（标题行 + 状态值）。 */
    private static void applyRowTextColor(View view, int depth) {
        if (depth > 2) return;
        if (view instanceof TextView) {
            ((TextView) view).setTextColor(textNormal());
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) applyRowTextColor(g.getChildAt(i), depth + 1);
        }
    }
    /** 底栏悬浮胶囊：与详情卡片/功能胶囊同一套「胶囊背景」控制。
     *  浅色档铺白底深描边，深色档铺半透深灰黑+白描边，比普通胶囊更实一点保证图标可读。 */
    public static GradientDrawable navBackground(Context ctx, float radiusDp) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        float density = ctx.getResources().getDisplayMetrics().density;
        bg.setCornerRadius(radiusDp * density);
        if (isDesignStyle(getStyle())) {
            bg.setColor(cardColor(ctx));
            bg.setStroke(Math.round(1 * density), cardStroke(ctx));
        } else {
            bg.setColor(chipIsLight() ? NAV_LIGHT : NAV_DARK);
            bg.setStroke(Math.round(1 * density), chipIsLight() ? NAV_LIGHT_STROKE : NAV_DARK_STROKE);
        }
        return bg;
    }

    /** 底栏文字色：跟随胶囊明暗，浅底深字、深底白字；选中态用强调色 */
    public static ColorStateList navTextColor(Context ctx) {
        int accent = designAccent(ctx, getStyle());
        int normal = customTextOr(textNormal(ctx), 1f);
        return new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{accent, normal});
    }
    /** 底栏图标色：跟随胶囊底色做对比，避免浅色胶囊上出现白图标看不见 */
    public static ColorStateList navIconTint(Context ctx) {
        int accent = designAccent(ctx, getStyle());
        int normal = customTextOr(textNormal(ctx), 1f);
        return new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{accent, normal});
    }

    /** 底栏选中指示器色：跟随胶囊底色，浅底用深色薄雾、深底用白色薄雾 */
    public static ColorStateList navIndicatorColor() {
        return ColorStateList.valueOf(chipIsLight() ? 0x2B101216 : 0x2BFFFFFF);
    }
    /**
     * 一次性给胶囊 TextView 应用「背景 + 内边距 + 文字色 + 滚动」：
     *  - 背景选中态(activated)：底色加浓、描边/文字用弹窗风格强调色；
     *  - 文字超长跑马灯，selected 为滚动开关（调用方用 select() 控制）；
     *  - 幂等：重复 apply 刷新背景/文字色，不重复叠加内边距。
     */
    public static void apply(TextView view, float radiusDp) {
        apply(view, radiusDp, true);
    }

    /**
     * 同 {@link #apply(TextView, float)}，但 marquee=false 时不安装跑马灯、不设置 selected 开关，
     * 供「超长省略中间、不滚动」的胶囊（如详情页选集）使用。
     */
    public static void apply(TextView view, float radiusDp, boolean marquee) {
        Context ctx = view.getContext();
        float density = ctx.getResources().getDisplayMetrics().density;
        int accent = designAccent(ctx, getStyle());
        boolean light = chipIsLight();
        int normal = cardColor(ctx);
        int selCustom = customSelectedBg(getStyle());
        int selectedBg = selCustom != -1 ? selCustom : (light ? GLASS_SELECTED : Color.argb(0xCC, 0x14, 0x18, 0x1F));
        int selStroke = customSelectedStroke(getStyle());
        int selAccent = customSelectedAccent(getStyle());
        int selectedStroke = selStroke != -1 ? selStroke : (selAccent != -1 ? selAccent : accent);
        int strokeNormal = cardStroke(ctx);
        GradientDrawable normalBg = new GradientDrawable();
        normalBg.setShape(GradientDrawable.RECTANGLE);
        normalBg.setCornerRadius(radiusDp * density);
        normalBg.setColor(normal);
        normalBg.setStroke(Math.round(density), strokeNormal);
        GradientDrawable selectedBg2 = new GradientDrawable();
        selectedBg2.setShape(GradientDrawable.RECTANGLE);
        selectedBg2.setCornerRadius(radiusDp * density);
        if (isDesignStyle(getStyle())) {
            applyDesignSelectedBg(selectedBg2, density, radiusDp, getStyle());
        } else if (getStyle() == STYLE_FOLLOW) {
            // 跟随档：背景=面板背景色、文字=面板文字色、描边统一1dp；
            // 选中态可用自定义 sel_bg 覆盖（复用外层 selCustom），否则用强调色半透明底
            if (selCustom != -1) {
                selectedBg2.setColor(selCustom);
            } else {
                int a = Color.argb(Math.round(Color.alpha(accent) * 0.32f),
                        Color.red(accent), Color.green(accent), Color.blue(accent));
                selectedBg2.setColor(a);
            }
            selectedBg2.setStroke(Math.round(density), accent);
        } else {
            // 非设计档（含深灰磨砂）：选中态用实心强调色（跟预览一致），
            // 避免选中/未选中都是深灰底、只靠 1dp 描边区分而看不出差别。
            // sel_bg 自定义优先（兼容旧设置）。
            if (selCustom != -1) {
                selectedBg2.setColor(selCustom);
            } else {
                selectedBg2.setColor(accent);
            }
            selectedBg2.setStroke(Math.round(density), selectedStroke);
        }
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_activated}, selectedBg2);
        states.addState(new int[]{android.R.attr.state_focused}, selectedBg2);
        states.addState(new int[]{}, normalBg);
        RippleDrawable ripple = new RippleDrawable(
                ColorStateList.valueOf(0x33FFFFFF), states, null);
        view.setBackground(ripple);
        view.setTextColor(new ColorStateList(
                new int[][]{
                        {android.R.attr.state_activated},
                        {android.R.attr.state_focused},
                        {}},
                new int[]{designSelectedText(getStyle()),
                          designSelectedText(getStyle()), textNormal(ctx)}));
        int[] pad = paddingFor(radiusDp);
        int px = Math.round(pad[0] * density), py = Math.round(pad[1] * density);
        view.setPadding(px, py, px, py);
        if (!(view instanceof com.google.android.material.chip.Chip)) {
            view.setSingleLine();
            if (marquee) {
                try {
                    view.setEllipsize(TextUtils.TruncateAt.MARQUEE);
                    view.setMarqueeRepeatLimit(-1);
                } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
                view.setHorizontalFadingEdgeEnabled(true);
                if (view.getTag(com.fongmi.android.tv.R.id.tag_chip_applied) == null) {
                    view.setTag(com.fongmi.android.tv.R.id.tag_chip_applied, Boolean.TRUE);
                    installAutoMarquee(view);
                }
            } else {
                // 省略中间模式：不滚动、不加 fading edge、不装 marquee 监听器
                view.setEllipsize(null);
                view.setHorizontalFadingEdgeEnabled(false);
                view.setSelected(false);
            }
        }
        if (marquee) updateMarquee(view);
    }
    /** 弹窗内胶囊：跟随弹窗风格明暗，与弹窗表面拉开对比；选中态=弹窗强调色实底。 */
    /**
     * 让 chip 与设置页分组标题（group_header「播放行为」）完全同款：
     * 14sp + 常规字重 + #99FFFFFF（60% 白）。
     * <p>60% 白在浅色面板上不可读，因此底色统一改为深色 scrim（与详情页选集
     * detailMode 同源），深浅面板都成立：深底 + 60% 白字。
     * 这样分类弹窗的观感与「播放行为」分组标题一致，不再随弹窗风格漂移。</p>
     */
    public static void applyGroupHeaderTextStyle(TextView view) {
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f);
        // 同 GroupHeaderUtil：必须传 null 才能清掉 XML 的 bold
        view.setTypeface(null, android.graphics.Typeface.NORMAL);
        try {
            Context ctx = view.getContext();
            float density = ctx.getResources().getDisplayMetrics().density;
            int accent = DialogThemeHelper.accent(ctx);
            int radius = Math.round(8 * density);
            int stroke = Math.max(1, Math.round(density));
            // 常态：深色 scrim 底 + 60% 白字（与分组标题同色）
            GradientDrawable nb = new GradientDrawable();
            nb.setShape(GradientDrawable.RECTANGLE);
            nb.setCornerRadius(radius);
            nb.setColor(0x40000000);              // 25% 黑，浅深面板上都压得住
            nb.setStroke(stroke, 0x33FFFFFF);
            // 选中：主题色底 + 实白字（保证选中态足够醒目）
            GradientDrawable sb = new GradientDrawable();
            sb.setShape(GradientDrawable.RECTANGLE);
            sb.setCornerRadius(radius);
            sb.setColor(accent);
            sb.setStroke(stroke, accent);
            StateListDrawable states = new StateListDrawable();
            states.addState(new int[]{android.R.attr.state_activated}, sb);
            states.addState(new int[]{android.R.attr.state_focused}, sb);
            states.addState(new int[]{}, nb);
            view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), states, null));
            view.setTextColor(new ColorStateList(
                    new int[][]{{android.R.attr.state_activated}, {android.R.attr.state_focused}, {}},
                    new int[]{0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF}));
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    public static void applyDialog(TextView view, float radiusDp) {
        Context ctx = view.getContext();
        float density = ctx.getResources().getDisplayMetrics().density;
        int accent = DialogThemeHelper.accent(ctx);
        int surface = DialogThemeHelper.surfaceColor(ctx);
        // 弹窗「内部」胶囊的文字/底色必须跟随「弹窗面板」明暗，而不是「胶囊背景」设置。
        // 这两套设置彼此独立：
        //   - 胶囊背景（chipIsLight）只管详情页线路胶囊等主界面胶囊；
        //   - 弹窗面板由弹窗风格单独控制（黑面板 / 白面板）。
        // 上一版误用 chipIsLight() 判定，导致「黑色弹窗面板 + 胶囊背景选中白磨砂」时
        // light=true，胶囊拿到深色文字 0xFF101216，黑面板里就成了黑字（看不清）。
        // 正确做法：只看 surface —— 黑面板出白字，白面板出黑字。
        boolean light = isLight(surface);
        // ★ 统一弹窗风格：胶囊的底色/描边/文字全部走 DialogThemeHelper 语义色，
        //   与弹窗外框、标题同源。不再使用写死的 DIALOG_CHIP_* 二选一配色。
        // 底色：在当前弹窗 surface 上做轻微区分（浅面板压暗一档、深面板提亮一档），
        //       保证胶囊边界可见，同时颜色跟随风格（霓虹/紫/iOS 等各自不同）。
        // 弹窗内胶囊归「弹窗风格」控制，不受「胶囊背景」设置影响：
        // 底色=面板色明暗变体、文字=面板文字色、描边与选中态=面板强调色，描边1dp。
        int normalBg = light ? darken(surface, 0.94f) : lighten(surface, 0.10f);
        int normalStroke = accent;
        int normalTx = DialogThemeHelper.primaryText(ctx);
        int selTx = isLight(accent) ? 0xFF101216 : 0xFFFFFFFF;
        GradientDrawable nb = new GradientDrawable();
        nb.setShape(GradientDrawable.RECTANGLE);
        nb.setCornerRadius(radiusDp * density);
        nb.setColor(normalBg);
        // 弹窗「内部」胶囊描边固定 1.0dp；外层大卡片单独用 1.5dp（见 dialogSurface）。
        nb.setStroke(Math.max(1, Math.round(density * 1.0f)), normalStroke);
        GradientDrawable sb = new GradientDrawable();
        sb.setShape(GradientDrawable.RECTANGLE);
        sb.setCornerRadius(radiusDp * density);
        sb.setColor(accent);
        StateListDrawable states = new StateListDrawable();
        // ★ 选中态只用 activated/focused，绝不认 state_selected：
        //   selected 已被 updateMarquee 用作「文字超长跑马灯」开关，长文本项会被设为
        //   selected=true，若这里也认 selected，就会把一堆未选中的长文本项染成强调色
        //   （图3「这么多选中」的根因）。ControlDialog 老控件已在 setScale() 里改走
        //   setActivated 语义，不再依赖 selected 表达选中。
        states.addState(new int[]{android.R.attr.state_checked}, sb);
        states.addState(new int[]{android.R.attr.state_activated}, sb);
        states.addState(new int[]{android.R.attr.state_focused}, sb);
        states.addState(new int[]{}, nb);
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33808080), states, null));
        view.setTextColor(new ColorStateList(
                new int[][]{
                        {android.R.attr.state_checked},
                        {android.R.attr.state_activated},
                        {android.R.attr.state_focused},
                        {}},
                new int[]{selTx, selTx, selTx, normalTx}));
        int px = Math.round(12 * density), py = Math.round(6 * density);
        view.setPadding(px, py, px, py);
        // MaterialChip 明确禁止 setEllipsize/setSingleLine（Chip.setEllipsize 会抛
        // UnsupportedOperationException: Text within a chip are not allowed to scroll），
        // 外观布局的 BottomSheet 递归遍历会把 Chip 当 TextView 传进来，必须跳过跑马灯设置。
        boolean isChip = view instanceof com.google.android.material.chip.Chip;
        if (!isChip) {
            try {
                view.setSingleLine();
                view.setEllipsize(TextUtils.TruncateAt.MARQUEE);
                view.setMarqueeRepeatLimit(-1);
            } catch (Throwable ignored) {
                // 其他自定义 TextView 子类也可能不支持跑马灯，忽略即可，不影响样式
            }
            if (view.getTag(com.fongmi.android.tv.R.id.tag_chip_applied) == null) {
                view.setTag(com.fongmi.android.tv.R.id.tag_chip_applied, Boolean.TRUE);
                installAutoMarquee(view);
            }
            updateMarquee(view);
        }
    }
    /**
     * 批量把一组选项 TextView 统一成「线路胶囊」同款外观（含 1dp 描边）。
     * <p>用于 ControlDialog 的缩放/播放/轨道/其它等选项组：这些控件原先用
     * {@code @drawable/shape_accent}，其未选中描边为 {@code #26FFFFFF}（15% 白），
     * 在白色弹窗面板上完全不可见，看起来「没有边框」，与详情页线路胶囊不一致。</p>
     *
     * @param views    选项控件（不可为 null）
     * @param radiusDp 圆角，与调用方原视觉一致即可（通常 8f 或 20f）
     */
    public static void applyDialogChips(java.util.List<? extends TextView> views, float radiusDp) {
        if (views == null) return;
        for (TextView v : views) {
            if (v == null) continue;
            applyDialog(v, radiusDp);
        }
    }

    /** 是否设计稿方案档位（选中态有自定义配色） */
    public static boolean isDesignStyle(int style) {
        return style == STYLE_AURORA || style == STYLE_DEEP
                || style == STYLE_FROST || style == STYLE_GRADIENT;
    }

    /** 设计稿方案的强调色：选中态用各自配色，其余档跟随弹窗 */
    public static int designAccent(Context ctx, int style) {
        int custom = com.fongmi.android.tv.setting.Setting.getChipStyleColor(style, "accent");
        if (custom != -1) return custom;
        switch (style) {
            case STYLE_AURORA: return AURORA_ACCENT;
            case STYLE_DEEP: return DEEP_SEL_BG;
            case STYLE_FROST: return FROST_SEL_BG;
            case STYLE_GRADIENT: return GRAD_SEL_A;
            default: return DialogThemeHelper.accent(ctx);
        }
    }

    /** 选中态背景色：优先读自定义 sel_bg，未设置返回 -1 由调用方走原逻辑 */
    public static int customSelectedBg(int style) {
        return com.fongmi.android.tv.setting.Setting.getChipStyleColor(style, "sel_bg");
    }
    /** 选中态描边：优先读 sel_stroke，未设置返回 -1 */
    public static int customSelectedStroke(int style) {
        return com.fongmi.android.tv.setting.Setting.getChipStyleColor(style, "sel_stroke");
    }
    /** 选中态强调色：优先读 sel_accent，未设置返回 -1 */
    public static int customSelectedAccent(int style) {
        return com.fongmi.android.tv.setting.Setting.getChipStyleColor(style, "sel_accent");
    }
    /** 选中态文字色：优先读自定义 sel_text，未设置返回 -1 */
    public static int customSelectedText(int style) {
        return com.fongmi.android.tv.setting.Setting.getChipStyleColor(style, "sel_text");
    }
    /** 设计稿方案选中态背景（供选择器预览复用） */
    public static void applyDesignSelectedBg(GradientDrawable d, float density, float radiusDp, int style) {
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(radiusDp * density);
        int selBg = customSelectedBg(style);
        if (selBg != -1) {
            d.setColor(selBg);
            d.setStroke(Math.max(1, Math.round(density)), designAccent(com.fongmi.android.tv.App.get(), style));
            return;
        }
        switch (style) {
            case STYLE_DEEP:
                d.setColor(DEEP_SEL_BG);
                d.setStroke(Math.max(1, Math.round(density)), DEEP_BG);
                break;
            case STYLE_FROST:
                d.setColor(FROST_SEL_BG);
                d.setStroke(Math.max(1, Math.round(density)), FROST_SEL_BG);
                break;
            case STYLE_GRADIENT:
                d.setOrientation(GradientDrawable.Orientation.TL_BR);
                d.setColors(new int[]{GRAD_SEL_A, GRAD_SEL_B});
                d.setStroke(Math.max(1, Math.round(density)), GRAD_SEL_A);
                break;
            case STYLE_AURORA:
            default:
                d.setColor(AURORA_SEL_BG);
                d.setStroke(Math.max(1, Math.round(density)), AURORA_ACCENT);
                break;
        }
    }

    /** 设计稿方案选中态文字色 */
    public static int designSelectedText(int style) {
        int custom = customSelectedText(style);
        if (custom != -1) return custom;
        // 选中态统一深底，文字一律白字，保证清晰
        return 0xFFFFFFFF;
    }

    /** 半透明色合成到白底后的亮度判定：行背景可能是半透明胶囊色，直接取 RGB 会误判。 */
    private static boolean isLightOnWhite(int c) {
        int a = android.graphics.Color.alpha(c);
        if (a < 255) {
            float t = a / 255f;
            int r = Math.round(android.graphics.Color.red(c) * t + 255 * (1 - t));
            int g = Math.round(android.graphics.Color.green(c) * t + 255 * (1 - t));
            int b = Math.round(android.graphics.Color.blue(c) * t + 255 * (1 - t));
            c = android.graphics.Color.rgb(r, g, b);
        }
        double lum = 0.299 * android.graphics.Color.red(c) + 0.587 * android.graphics.Color.green(c) + 0.114 * android.graphics.Color.blue(c);
        return lum > 160;
    }

    private static boolean isLight(int c) {
        return 0.299 * android.graphics.Color.red(c) + 0.587 * android.graphics.Color.green(c) + 0.114 * android.graphics.Color.blue(c) > 160;
    }
    /** 在保留 alpha 的前提下按比例压暗颜色（浅面板胶囊底） */
    private static int darken(int c, float factor) {
        return android.graphics.Color.argb(android.graphics.Color.alpha(c),
                Math.round(android.graphics.Color.red(c) * factor),
                Math.round(android.graphics.Color.green(c) * factor),
                Math.round(android.graphics.Color.blue(c) * factor));
    }
    /** 在保留 alpha 的前提下向白色提亮（深面板胶囊底，amount=0..1） */
    private static int lighten(int c, float amount) {
        return android.graphics.Color.argb(android.graphics.Color.alpha(c),
                Math.round(android.graphics.Color.red(c) + (255 - android.graphics.Color.red(c)) * amount),
                Math.round(android.graphics.Color.green(c) + (255 - android.graphics.Color.green(c)) * amount),
                Math.round(android.graphics.Color.blue(c) + (255 - android.graphics.Color.blue(c)) * amount));
    }
    /** 选中态开关：只联动背景(activated)；跑马灯由 installAutoMarquee 按文字是否溢出自动决定 */
    public static void select(TextView view, boolean on) {
        view.setActivated(on);
        updateMarquee(view);
    }

    /** 文字变化/布局后调用：只有文字宽度超过胶囊可用宽度(显示不全)时才跑马灯。
     *  ★ selected 现在只服务跑马灯，不再表达选中态——所有弹窗胶囊的选中统一用
     *    activated（ChipThemeHelper.select / setActivated），state list 也只认 activated。
     *    这样长文本项即使 selected=true 也不会被误染成强调色（图3「这么多选中」的根因）。 */
    public static void updateMarquee(TextView v) {
        if (v == null || v.getTag(com.fongmi.android.tv.R.id.tag_chip_applied) == null) return;
        CharSequence text = v.getText();
        if (text == null || text.length() == 0) { v.setSelected(false); return; }
        float avail = v.getWidth() - v.getPaddingLeft() - v.getPaddingRight();
        if (avail <= 0) { v.setSelected(false); return; }
        float need = v.getPaint().measureText(text.toString());
        v.setSelected(need > avail + 0.5f);
    }

    /**
     * 给胶囊装上「按需跑马灯」：在文字变化、尺寸变化后自动测量，
     * 只有真正显示不全才滚动，显示得下时保持静止。
     */
    private static void installAutoMarquee(TextView v) {
        // 只装一次：用一个自定义 key（-1 非法资源 id 不可用），这里复用 view 的 tag key 机制
        if (v.getTag(0x7F000001) != null) return;
        v.setTag(0x7F000001, Boolean.TRUE);
        v.addOnLayoutChangeListener((view, l, t, r, b, ol, ot, or, ob) -> updateMarquee((TextView) view));
        v.post(() -> updateMarquee(v));
    }
}
