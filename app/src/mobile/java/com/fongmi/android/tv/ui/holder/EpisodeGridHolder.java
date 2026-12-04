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
        // 以下均为不变属性，构造时设一次即可，避免每次 onBind 重复设置（快速滚动性能）。
        binding.text.setMinimumHeight(ResUtil.dp2px(40));
        binding.text.setMarqueeRepeatLimit(-1);
        binding.text.setSingleLine(true);
        binding.text.setFocusable(true);
        // 不设 setFocusableInTouchMode(true)：触摸第一次点击只给焦点、不触发 onClick，需点两次才播放
    }
    /** 换源后宽度变化：更新持有的统一宽度，下次 initView 用新值。 */
    private int currentChipW = 0;
    @Override
    public void applyChipWidth(int chipW) {
        this.currentChipW = chipW;
    }

    @Override
    public void initView(Episode item) {
        // 选中态用 activated（高亮焦点只给当前集）
        binding.text.setActivated(item.isSelected());
        // 禁用跑马灯：文字过长时改为「省略中间」，保持静止不滚动
        binding.text.setSelected(false);
        binding.text.setEllipsize(null);
        if (fixedChipWidth && currentChipW > 0) {
            // 等宽模式：铺得满一行时才走这里，所有胶囊同宽、左右对齐。
            binding.text.setMinimumWidth(0);
            binding.text.setMaxWidth(Integer.MAX_VALUE);
            int chipW = currentChipW;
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
            com.google.android.flexbox.FlexboxLayoutManager.LayoutParams flp;
            if (currentChipW > 0) {
                // 宽度已算好：定宽铺满，多列对齐
                flp = new com.google.android.flexbox.FlexboxLayoutManager.LayoutParams(
                        currentChipW, com.google.android.flexbox.FlexboxLayoutManager.LayoutParams.WRAP_CONTENT);
                flp.setFlexShrink(0);
                flp.setFlexGrow(0);
            } else {
                // 铺不满一行：按文字自适应（WRAP_CONTENT），不做等宽/压缩
                flp = new com.google.android.flexbox.FlexboxLayoutManager.LayoutParams(
                        com.google.android.flexbox.FlexboxLayoutManager.LayoutParams.WRAP_CONTENT,
                        com.google.android.flexbox.FlexboxLayoutManager.LayoutParams.WRAP_CONTENT);
            }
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
        // 文字过长时省略中间（不跑马灯）：按当前胶囊宽度估算可显示字数
        String name = item.getDisplayName();
        int availW = 0;
        if (currentChipW > 0) {
            availW = currentChipW - binding.text.getPaddingLeft() - binding.text.getPaddingRight();
        } else if (binding.text.getWidth() > 0) {
            availW = binding.text.getWidth() - binding.text.getPaddingLeft() - binding.text.getPaddingRight();
        }
        if (availW > 0) {
            binding.text.setText(ellipsizeToWidth(name, availW, binding.text.getPaint()));
        } else {
            binding.text.setText(name);
        }
        binding.text.setOnClickListener(v -> listener.onItemClick(item));
    }

    /** 按像素宽度省略中间：超长时保留开头 head 与结尾 tail，中间用 … 代替。 */
    private static String ellipsizeToWidth(String text, int availW, android.text.TextPaint paint) {
        if (text == null || paint == null || availW <= 0) return text == null ? "" : text;
        if (paint.measureText(text) <= availW) return text;
        float ellipsisW = paint.measureText("…");
        int len = text.length();
        // 从头尾各取一半预算，逐字符累加直到放不下
        int budget = Math.max(0, (int) ((availW - ellipsisW) * 0.98f));
        int head = 0, tail = 0, hw = 0, tw = 0;
        while (head + tail < len) {
            // 交替从头/尾取字符，优先让两边均衡
            if (head <= tail && head < len) {
                float w = paint.measureText(text.substring(head, head + 1));
                if (hw + tw + w > budget) break;
                hw += w; head++;
            } else if (tail < len - head) {
                float w = paint.measureText(text.substring(len - tail - 1, len - tail));
                if (hw + tw + w > budget) break;
                tw += w; tail++;
            } else break;
        }
        if (head <= 0 && tail <= 0) return text.substring(0, Math.min(1, len));
        return text.substring(0, head) + "…" + text.substring(len - tail);
    }
}
