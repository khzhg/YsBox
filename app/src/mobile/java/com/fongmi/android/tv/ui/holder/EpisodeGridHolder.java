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

    public EpisodeGridHolder(@NonNull AdapterEpisodeGridBinding binding, EpisodeAdapter.OnClickListener listener) {
        this(binding, listener, false, false);
    }

    public EpisodeGridHolder(@NonNull AdapterEpisodeGridBinding binding, EpisodeAdapter.OnClickListener listener, boolean fixedWidth) {
        this(binding, listener, fixedWidth, false);
    }

    public EpisodeGridHolder(@NonNull AdapterEpisodeGridBinding binding, EpisodeAdapter.OnClickListener listener, boolean fixedWidth, boolean fixedChipWidth) {
        super(binding.getRoot());
        this.binding = binding;
        this.listener = listener;
        this.fixedWidth = fixedWidth;
        this.fixedChipWidth = fixedChipWidth;
    }

    @Override
    public void initView(Episode item) {
        com.fongmi.android.tv.ui.dialog.ChipThemeHelper.select(binding.text, item.isSelected());
        // 显示紧凑后的名称（已去除公共前缀，只留歌名/集数）
        String name = item.getDisplayName();
        binding.text.setText(name);
        // 宽度随文字自适应；超长时跑马灯滚动（照线路胶囊）
        binding.text.setMinimumHeight(ResUtil.dp2px(40));
        binding.text.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
        binding.text.setMarqueeRepeatLimit(-1);
        binding.text.setSingleLine(true);
        binding.text.setFocusable(true);
        binding.text.setFocusableInTouchMode(true);
        binding.text.setSelected(true); // 选中态持续跑马灯
        if (fixedWidth) {
            binding.text.setMinimumWidth(0);
            binding.text.setMaxWidth(Integer.MAX_VALUE);
            binding.text.setLayoutParams(new android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.WRAP_CONTENT));
        } else if (fixedChipWidth) {
            // Flexbox 等宽：每个胶囊固定宽度，列数由 Flexbox 按屏宽自动算；文字超长跑马灯
            int chipW = Math.max(ResUtil.dp2px(140), ResUtil.getScreenWidth() / 3 - ResUtil.dp2px(16));
            // 关键：Flexbox 测量 item 根布局的 LayoutParams；用 Flexbox 专属参数固定宽度、禁止压缩
            com.google.android.flexbox.FlexboxLayoutManager.LayoutParams flp =
                    new com.google.android.flexbox.FlexboxLayoutManager.LayoutParams(chipW, ResUtil.dp2px(44));
            flp.setFlexShrink(0);
            flp.setFlexGrow(0);
            flp.setMargins(ResUtil.dp2px(2), ResUtil.dp2px(2), ResUtil.dp2px(2), ResUtil.dp2px(2));
            itemView.setLayoutParams(flp);
            android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT);
            binding.text.setLayoutParams(lp);
            binding.text.setMinimumWidth(0);
            binding.text.setMaxWidth(Integer.MAX_VALUE);
        } else {
            binding.text.setMinimumWidth(ResUtil.dp2px(48));
            binding.text.setMaxWidth(ResUtil.getScreenWidth() - ResUtil.dp2px(48));
        }
        binding.text.setOnClickListener(v -> listener.onItemClick(item));
    }
}
