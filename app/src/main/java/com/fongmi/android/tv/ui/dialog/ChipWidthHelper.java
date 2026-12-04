package com.fongmi.android.tv.ui.dialog;

import android.text.TextPaint;
import android.view.View;

import java.util.List;

/**
 * 胶囊「等宽铺满」算法统一入口（选集 / 分类 / 筛选 / 播放队列共用），减少重复造轮。
 *
 * <p>规则（与详情页选集一致）：</p>
 * <ol>
 *   <li>量出最长文字：ideal = max(minChip, maxText + padH)；</li>
 *   <li>fit = avail / (ideal + margin)；</li>
 *   <li>铺不满一行：宽 = max(ideal, 高度 * 1.6)，保持等宽且比例好看；</li>
 *   <li>铺得满一行：cols = min(maxCols, fit)，cols&gt;1 时少塞一个铺满，
 *       chipW = avail / cols - margin。</li>
 * </ol>
 * 保证 n 个胶囊 + n*margin 之和恒等于 avail，左右严格对齐、不溢出容器。
 */
public final class ChipWidthHelper {

    private ChipWidthHelper() {}

    /**
     * @param names   所有显示名（用于量最宽文字）
     * @param paint   样本 TextView 的 TextPaint
     * @param padH    胶囊左右内边距之和(px)
     * @param avail   可用总宽度(px) —— 必须用容器「真实内容区」宽度
     * @param margin  每个 item 左右 margin 之和(px)，必须与 render 画的一致
     * @param minChip 胶囊最小宽度(px)
     * @param maxCols 一行最多列数
     * @param chipH   胶囊高度(px)，用于铺不满时的宽高比
     * @return 统一胶囊宽度(px)；0 表示参数无效
     */
    public static int uniform(List<String> names, TextPaint paint, int padH,
                              int avail, int margin, int minChip, int maxCols, int chipH) {
        // 最少 1 列：不强制多列，保持等宽铺满、左右对齐
        return uniform(names, paint, padH, avail, margin, minChip, maxCols, chipH, 1);
    }

    /**
     * @param minCols 最少保证一行放几个胶囊（1 = 不强制多列）。
     *                仅用于封顶「最长文字」不超过整行宽度，避免胶囊溢出容器；
     *                不改变自然列数，等宽铺满、左右对齐。
     */
    public static int uniform(List<String> names, TextPaint paint, int padH,
                              int avail, int margin, int minChip, int maxCols, int chipH, int minCols) {
        if (names == null || names.isEmpty() || paint == null || avail <= 0) return 0;
        int maxText = 0;
        for (String s : names) {
            String nm = s == null ? "" : s;
            maxText = Math.max(maxText, (int) Math.ceil(paint.measureText(nm)));
        }
        // ★ 宽度封顶：仅防止「最长文字 + 内边距」超过整行宽度导致胶囊溢出容器。
        //          minCols=1 时等价于不封顶，不强制多列，保持等宽铺满、左右对齐。
        int minColsSafe = Math.max(1, Math.min(maxCols, minCols));
        int cap = avail / minColsSafe - margin;
        if (cap < minChip) cap = minChip;
        // 理想宽度 = 最长文字 + 内边距（保证文字完整显示，不截断），但不超过 cap
        int ideal = Math.max(minChip, Math.min(maxText + padH, cap));
        // 一行最多能放几个
        int fit = Math.max(1, avail / Math.max(1, ideal + margin));
        // 铺不满一行：也保持等宽，但宽度至少为高度的 1.6 倍
        if (names.size() < fit) {
            int wideMin = (int) (chipH * 1.6f);
            return Math.max(ideal, Math.max(minChip, wideMin));
        }
        // 铺得满一行：拉伸铺满。原逻辑固定 cols--（少塞一个），当 fit 小或
        // 总数刚好能被 fit 整除时，会让最后一行落单（图4「2015以前」单独一行）。
        // 改进：仅当「用 fit 列时胶囊明显偏窄、减一列能显著变宽」才 cols--，
        // 否则保持 fit 列，让每项都尽量铺满且不留孤行。
        int cols = Math.min(maxCols, fit);
        if (cols > 1) {
            int wFit = avail / cols - margin;
            int wLess = avail / (cols - 1) - margin;
            // 减一列能让胶囊宽至少增加 15% 才减；并且减去后每行列数仍能整除或接近
            if (cols > minColsSafe && wLess >= wFit * 1.15f && names.size() % (cols - 1) != 1) cols = cols - 1;
        }
        return Math.max(minChip, avail / cols - margin);
    }

    /**
     * 详情页选集胶囊宽度（按用户规则）：
     * <ol>
     *   <li>先自适应：所有 chip 按各自文字宽度排布，若能放进一行（含只有 1 个），
     *       返回 0 → holder 走 WRAP_CONTENT 靠左，不拉伸；</li>
     *   <li>放不下但用「最长文字等宽」也放得下（n &lt;= fit）：返回等宽 = 最长文字+padding，
     *       靠左不铺满；</li>
     *   <li>超过一行（n &gt; fit）：用分位数宽度对齐铺满。基准列数 = fit；
     *       若剩余空间够塞下第 fit+1 个的「半个以上」，则挤成 fit+1 列
     *       （即"超出一点就压缩多一列"）；若最长文字超过容器一半，则只放 1 列。</li>
     * </ol>
     * 返回值 0 表示走自适应，&gt;0 表示统一等宽宽度。
     *
     * @param avail   容器真实内容区宽度(px)
     * @param margin  每个 item 左右 margin 之和(px)，必须与 holder 渲染一致
     * @param chipH   胶囊高度(px)
     */
    public static int uniformTight(List<String> names, TextPaint paint, int padH,
                                   int avail, int margin, int minChip, int maxCols, int chipH) {
        if (names == null || names.isEmpty() || paint == null || avail <= 0) return 0;
        int n = names.size();
        // 量出最长文字宽
        int maxText = 0;
        for (String s : names) {
            int tw = (int) Math.ceil(paint.measureText(s == null ? "" : s));
            if (tw > maxText) maxText = tw;
        }
        // 宽必须比高长（至少比 chipH 高度多 1/4），否则按 chipH*1.25 起
        int minByRatio = (int) (chipH * 1.25f);
        // 最小可用胶囊宽：能容纳最长文字 + 内边距
        // ★ 封顶到容器可用宽：长章节名（needW > avail）时必须收窄到整行，
        //   否则单个胶囊会突破屏幕右边缘（选集溢出根因），超长文字由 holder 省略中间处理。
        int maxOne = Math.max(minChip, avail - margin);
        int needW = Math.min(maxOne, Math.max(Math.max(minChip, minByRatio), maxText + padH));
        // 一行按 needW 最多能放几列（封顶 maxCols，至少 1）
        int cols = Math.max(1, Math.min(maxCols, avail / Math.max(1, needW + margin)));
        if (n <= cols) {
            // 全部放得进一行：等宽靠左，不铺满（宽=needW，保证宽>高）
            return needW;
        }
        // 超过一行：按“尽量多的列”铺满整行，等宽
        // 列数从 cols 逐步回退，直到该列宽 >= needW（避免被最长文字挤爆）
        int w = 0;
        for (int c = cols; c >= 1; c--) {
            w = avail / c - margin;
            if (w >= needW) return w;
        }
        // 一列都放不下（文字实在太长）：返回 needW，让跑马灯/省略处理
        return needW;
    }
    /**
     * 可用宽度：优先用容器真实测量宽度（彻底避免溢出），未测量时回退「屏宽 - 左右 padding」。
     *
     * @param measured          已测量的容器（RecyclerView / list），未测量(getWidth=0)时用兜底
     * @param fallbackPaddingDp 兜底时容器左右 padding(dp)
     */
    public static int availOf(View measured, int fallbackPaddingDp) {
        int w = measured != null ? measured.getWidth() : 0;
        if (w > 0) return w;
        return com.fongmi.android.tv.utils.ResUtil.getScreenWidth()
                - com.fongmi.android.tv.utils.ResUtil.dp2px(fallbackPaddingDp);
    }
}
