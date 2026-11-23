package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import com.fongmi.android.tv.R;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.utils.EpisodeTitleCompact;
import com.fongmi.android.tv.databinding.AdapterEpisodeGridBinding;
import com.fongmi.android.tv.databinding.AdapterEpisodeHoriBinding;
import com.fongmi.android.tv.ui.base.BaseEpisodeHolder;
import com.fongmi.android.tv.ui.base.ViewType;
import com.fongmi.android.tv.ui.holder.EpisodeGridHolder;
import com.fongmi.android.tv.ui.holder.EpisodeHoriHolder;

import java.util.ArrayList;
import java.util.List;

public class EpisodeAdapter extends RecyclerView.Adapter<BaseEpisodeHolder> {

    private final OnClickListener listener;
    private final List<Episode> mItems;
    private final int viewType;

    public EpisodeAdapter(OnClickListener listener, int viewType) {
        this(listener, viewType, new ArrayList<>());
    }
    private boolean detailMode;
    /** 弹窗内：胶囊必须跟随「弹窗风格」，不受「胶囊背景」(chip_style) 设置影响 */
    private boolean dialogMode;
    public EpisodeAdapter dialogMode() { this.dialogMode = true; return this; }
    /** 详情页固定列网格：chip 等宽等分，不再按文字长度自适应宽度 */
    private boolean fixedWidth;
    /** 详情页 Flexbox：chip 固定等宽、自动换行（列数随屏宽自动算） */
    private boolean fixedChipWidth;
    /** 详情页 Flexbox：胶囊宽度随文字长度自适应（短字窄、长字宽），自动换行 */
    private boolean autoWidth;
    /** 详情页统一胶囊宽度(px)：由全集最宽文字算出，所有胶囊同宽，n 个刚好铺满整行 */
    private int uniformChipW;
    public int getUniformChipW() { return uniformChipW; }
    public EpisodeAdapter autoWidth() {
        this.autoWidth = true;
        return this;
    }

    /** 详情页宿主打开：chip 用深色 scrim 底 + 白字，保证浅色壁纸下可读 */
    public EpisodeAdapter detailMode() {
        this.detailMode = true;
        return this;
    }

    /** 详情页选集网格：chip 铺满格宽（配合 GridLayoutManager 固定列数，每排对齐） */
    public EpisodeAdapter fixedWidth() {
        this.fixedWidth = true;
        return this;
    }

    public boolean isFixedWidth() {
        return fixedWidth;
    }
    public EpisodeAdapter fixedChipWidth() {
        this.fixedChipWidth = true;
        return this;
    }

    public boolean isFixedChipWidth() {
        return fixedChipWidth;
    }
    public void setFixedChipWidth(boolean value) {
        this.fixedChipWidth = value;
    }

    public EpisodeAdapter(OnClickListener listener, int viewType, ArrayList<Episode> items) {
        this.listener = listener;
        this.viewType = viewType;
        this.mItems = items;
    }

    public interface OnClickListener {

        void onItemClick(Episode item);
    }

    public void addAll(List<Episode> items) {
        mItems.clear();
        mItems.addAll(items);
        if (detailMode) EpisodeTitleCompact.applyForce(items);
        else EpisodeTitleCompact.apply(items);
        uniformChipW = 0; // 集数变了，统一宽度需重算
        notifyDataSetChanged();
    }

    /**
     * 计算详情页统一胶囊宽度：
     *  1) 用「全集里最宽的文字」作为基准宽度 -> 所有胶囊同宽，左右严格对齐
     *  2) 按基准宽度算出一行最多放几个 n
     *  3) 胶囊宽度 = 整行可用宽 / n - 间距 -> n 个刚好铺满整行，不挤不留空
     * 文字比胶囊宽的部分由跑马灯滚动显示。
     */
    private int computeUniformChipW(android.widget.TextView sample) {
        if (mItems.isEmpty() || sample == null) return 0;
        android.text.TextPaint paint = new android.text.TextPaint(sample.getPaint());
        int maxText = 0;
        for (Episode e : mItems) {
            String nm = e == null ? null : e.getDisplayName();
            if (nm == null) nm = "";
            maxText = Math.max(maxText, (int) Math.ceil(paint.measureText(nm)));
        }
        int padH = sample.getPaddingLeft() + sample.getPaddingRight();
        int minChip = com.fongmi.android.tv.utils.ResUtil.dp2px(44);
        int baseChip = Math.max(minChip, maxText + padH);   // 基准 = 最宽文字 + 内边距
        int margin = com.fongmi.android.tv.utils.ResUtil.dp2px(3) * 2; // item 左右 margin 合计
        int avail = com.fongmi.android.tv.utils.ResUtil.getScreenWidth() - com.fongmi.android.tv.utils.ResUtil.dp2px(32);
        if (avail <= 0) return baseChip;
        // 一行最多放几个：只由屏幕能容纳多少决定，不受「实际集数」限制
        // （若按集数限制，只有1集时 n=1 -> 单个胶囊会被拉满整行，这就是"原声版"占满的问题）
        int n = Math.max(1, Math.min(8, avail / Math.max(1, baseChip + margin)));
        // 拉伸铺满：n 个胶囊 + 各自间距 = 整行宽
        int chipW = avail / n - margin;
        return Math.max(minChip, chipW);
    }

    public int getPosition() {
        for (int i = 0; i < mItems.size(); i++) if (mItems.get(i).isSelected()) return i;
        return 0;
    }

    public int getPosition(Episode item) {
        return mItems.indexOf(item);
    }

    public Episode getActivated() {
        return mItems.get(getPosition());
    }

    public Episode getNext() {
        int current = getPosition();
        int max = getItemCount() - 1;
        current = ++current > max ? max : current;
        return mItems.get(current);
    }

    public Episode getPrev() {
        int current = getPosition();
        current = --current < 0 ? 0 : current;
        return mItems.get(current);
    }

    public List<Episode> getItems() {
        return mItems;
    }

    public boolean isEmpty() {
        return getItemCount() == 0;
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    @Override
    public int getItemViewType(int position) {
        return viewType;
    }

    @Override
    public void onBindViewHolder(@NonNull BaseEpisodeHolder holder, int position) {
        // autoWidth 模式：胶囊宽度由各文字自身长度决定（WRAP_CONTENT），无需统一宽度
        holder.initView(mItems.get(position));
    }

    @NonNull
    @Override
    public BaseEpisodeHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == ViewType.HORI) {
            AdapterEpisodeHoriBinding binding = AdapterEpisodeHoriBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
            if (detailMode) {
                com.fongmi.android.tv.ui.dialog.ChipThemeHelper.apply(binding.text, 8f);
            }
            return new EpisodeHoriHolder(binding, listener);
        } else {
            AdapterEpisodeGridBinding binding = AdapterEpisodeGridBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
            // 弹窗内跟随弹窗风格；详情页/非弹窗才跟随「胶囊背景」(chip_style)
            if (dialogMode) com.fongmi.android.tv.ui.dialog.ChipThemeHelper.applyDialog(binding.text, 8f);
            else com.fongmi.android.tv.ui.dialog.ChipThemeHelper.apply(binding.text, 8f);
            if (autoWidth && uniformChipW <= 0) {
                // 首次创建时（此时 chip 主题/字号/内边距已就绪）算出统一宽度
                uniformChipW = computeUniformChipW(binding.text);
            }
            if (fixedWidth && !autoWidth) {
                // 固定列网格：item 根布局改为 match_parent，由 GridLayoutManager 等分列宽，chip 铺满
                RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                binding.getRoot().setLayoutParams(lp);
                // 用带 margin 的 LayoutParams：直接 new FrameLayout.LayoutParams 会清掉 XML 的 layout_margin，
                // 导致 4 个 chip 相互紧贴。这里显式留出间距，左右 margin 相同 -> 每排左右缘严格对齐。
                android.widget.FrameLayout.LayoutParams tlp = new android.widget.FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                int gap = com.fongmi.android.tv.utils.ResUtil.dp2px(3);
                tlp.setMargins(gap, gap, gap, gap);
                binding.text.setLayoutParams(tlp);
            }
            return new EpisodeGridHolder(binding, listener, fixedWidth, fixedChipWidth, autoWidth, uniformChipW);
        }
    }
}