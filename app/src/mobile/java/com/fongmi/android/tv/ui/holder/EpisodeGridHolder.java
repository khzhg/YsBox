package com.fongmi.android.tv.ui.holder;

import androidx.annotation.NonNull;

import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.databinding.AdapterEpisodeGridBinding;
import com.fongmi.android.tv.ui.adapter.EpisodeAdapter;
import com.fongmi.android.tv.ui.base.BaseEpisodeHolder;
import com.fongmi.android.tv.utils.ResUtil;

public class EpisodeGridHolder extends BaseEpisodeHolder {

    private final EpisodeAdapter.OnClickListener listener;
    private final AdapterEpisodeGridBinding binding;
    /** 固定列网格：chip 等宽铺满格子 */
    private final boolean fixedWidth;
    /** Flexbox 等宽模式：chip 固定宽度、自动换行 */
    private final boolean fixedChipWidth;
    /** Flexbox 统一宽度模式：所有胶囊同宽（=最宽文字），n 个刚好铺满整行，左右对齐 */
    private final boolean autoWidth;
    /** 统一胶囊宽度(px)：0 表示未就绪，此时退回自适应 */
    private final int uniformChipW;

    public EpisodeGridHolder(@NonNull AdapterEpisodeGridBinding binding, EpisodeAdapter.OnClickListener listener) {
        this(binding, listener, false, false, false, 0);
    }
    public EpisodeGridHolder(@NonNull AdapterEpisodeGridBinding binding, EpisodeAdapter.OnClickListener listener, boolean fixedWidth) {
        this(binding, listener, fixedWidth, false, false, 0);
    }
    public EpisodeGridHolder(@NonNull AdapterEpisodeGridBinding binding, EpisodeAdapter.OnClickListener listener, boolean fixedWidth, boolean fixedChipWidth) {
        this(binding, listener, fixedWidth, fixedChipWidth, false, 0);
    }
    public EpisodeGridHolder(@NonNull AdapterEpisodeGridBinding binding, EpisodeAdapter.OnClickListener listener, boolean fixedWidth, boolean fixedChipWidth, boolean autoWidth) {
        this(binding, listener, fixedWidth, fixedChipWidth, autoWidth, 0);
    }
    public EpisodeGridHolder(@NonNull AdapterEpisodeGridBinding binding, EpisodeAdapter.OnClickListener listener, boolean fixedWidth, boolean fixedChipWidth, boolean autoWidth, int uniformChipW) {
        super(binding.getRoot());
        this.binding = binding;
        this.listener = listener;
        this.fixedWidth = fixedWidth;
        this.fixedChipWidth = fixedChipWidth;
        this.autoWidth = autoWidth;
        this.uniformChipW = uniformChipW;
    }
    /** 换源后宽度变化：更新持有的统一宽度，下次 initView 用新值。 */
    private int currentChipW = 0;
    @Override
    public void applyChipWidth(int chipW) {
        this.currentChipW = chipW;
    }

    @Override
    public void initView(Episode item) {
        // 选中态用 activated（高亮焦点只给当前集）；selected 常驻给跑马灯用，二者不冲突
        binding.text.setActivated(item.isSelected());
        // 显示紧凑后的名称（已去除公共前缀，只留歌名/集数）
        String name = item.getDisplayName();
        binding.text.setText(name);
        // 跑马灯：文字超长时滚动显示完整内容
        binding.text.setMinimumHeight(ResUtil.dp2px(40));
        binding.text.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
        binding.text.setMarqueeRepeatLimit(-1);
        binding.text.setSingleLine(true);
        binding.text.setFocusable(true);
        binding.text.setFocusableInTouchMode(true);
        // 跑马灯由 ChipThemeHelper 按文字是否溢出自动决定（显示全了不滚动）
        binding.text.setSelected(false);
        if (fixedChipWidth) {
            // 等宽模式优先：setEpisodeAdapter 会在选集>=2时打开 fixedChipWidth，
            // 但 adapter 初始化时还带了 autoWidth()；原判断顺序把 autoWidth 放前面，
            // 导致 fixedChipWidth 的等宽逻辑永远走不到，按钮宽度随文字长短变化（"没有等宽"）。
            // 这里让 fixedChipWidth 优先，保证所有胶囊同一宽度、左右对齐。
            binding.text.setMinimumWidth(0);
            binding.text.setMaxWidth(Integer.MAX_VALUE);
            // 用 Adapter 的列数优化算法算出的统一宽度（最长文字基准 + 尽量多放），
            // 所有胶囊严格同宽、左右对齐；长文字（如"05 [534.02MB]"）由跑马灯滚动，不撑宽按钮。
            int chipW = currentChipW > 0 ? currentChipW : (uniformChipW > 0 ? uniformChipW
                    : (ResUtil.getScreenWidth() - ResUtil.dp2px(32)) / 3 - ResUtil.dp2px(6));
            int margin = ResUtil.dp2px(3);
            com.google.android.flexbox.FlexboxLayoutManager.LayoutParams flp =
                    new com.google.android.flexbox.FlexboxLayoutManager.LayoutParams(chipW, ResUtil.dp2px(44));
            flp.setFlexShrink(0);
            flp.setFlexGrow(0);
            flp.setMargins(margin, margin, margin, margin);
            itemView.setLayoutParams(flp);
            android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT);
            binding.text.setLayoutParams(lp);
        } else if (autoWidth) {
            // 统一宽度铺满：
            //   宽度由 Adapter 用「全集最宽文字」统一算出（所有胶囊同宽 -> 左右严格对齐）
            //   个数 n 已按基准宽度算好，chipW = 整行/n - 间距 -> n 个刚好铺满，不挤不留空
            //   个别文字若仍略超出（字体取整误差），由跑马灯滚动显示
            binding.text.setHorizontalFadingEdgeEnabled(false);
            int chipW = uniformChipW;
            if (chipW <= 0) {
                // 兜底：宽度未就绪时按屏幕宽度估一个
                int avail = ResUtil.getScreenWidth() - ResUtil.dp2px(32);
                chipW = Math.max(ResUtil.dp2px(44), avail / 3 - ResUtil.dp2px(6));
            }
            com.google.android.flexbox.FlexboxLayoutManager.LayoutParams flp =
                    new com.google.android.flexbox.FlexboxLayoutManager.LayoutParams(
                            chipW, com.google.android.flexbox.FlexboxLayoutManager.LayoutParams.WRAP_CONTENT);
            flp.setFlexShrink(0); // 定宽，禁止压缩
            flp.setFlexGrow(0);   // 定宽，禁止拉伸
            flp.setMargins(ResUtil.dp2px(3), ResUtil.dp2px(3), ResUtil.dp2px(3), ResUtil.dp2px(3));
            itemView.setLayoutParams(flp);

            binding.text.setMinWidth(0);
            binding.text.setMaxWidth(Integer.MAX_VALUE);
            android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    com.google.android.flexbox.FlexboxLayoutManager.LayoutParams.WRAP_CONTENT);
            binding.text.setLayoutParams(lp);
            binding.text.setGravity(android.view.Gravity.CENTER);
        } else if (fixedWidth) {
            binding.text.setMinimumWidth(0);
            binding.text.setMaxWidth(Integer.MAX_VALUE);
            binding.text.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.WRAP_CONTENT));
        } else {
            binding.text.setMinimumWidth(ResUtil.dp2px(48));
            binding.text.setMaxWidth(ResUtil.getScreenWidth() - ResUtil.dp2px(48));
        }
        binding.text.setOnClickListener(v -> listener.onItemClick(item));
        binding.text.post(() -> com.fongmi.android.tv.ui.dialog.ChipThemeHelper.updateMarquee(binding.text));
    }
}
