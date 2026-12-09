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
    /** 详情页统一胶囊宽度(px)：由容器真实宽度算出，所有胶囊同宽，n 个刚好铺满整行 */
    private int uniformChipW;
    /** 宿主 RecyclerView：用于读取容器真实内容宽度，避免写死屏宽导致右侧留空 */
    private androidx.recyclerview.widget.RecyclerView hostRv;
    public int getUniformChipW() { return uniformChipW; }

    @Override
    public void onAttachedToRecyclerView(@NonNull androidx.recyclerview.widget.RecyclerView recyclerView) {
        super.onAttachedToRecyclerView(recyclerView);
        hostRv = recyclerView;
    }

    @Override
    public void onDetachedFromRecyclerView(@NonNull androidx.recyclerview.widget.RecyclerView recyclerView) {
        super.onDetachedFromRecyclerView(recyclerView);
        if (hostRv == recyclerView) hostRv = null;
    }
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
        if (detailMode) {
            // 完全取消过滤：显示原始完整名称（含字幕组等全部信息）。
            // 清空 displayName 让 getDisplayName() 回退到 getRawDisplayName()。
            for (Episode e : items) if (e != null) e.setDisplayName(null);
        } else {
            EpisodeTitleCompact.apply(items);
        }
        uniformChipW = 0; // 集数变了，统一宽度需重算
        notifyDataSetChanged();
    }

    /**
     * 计算详情页统一胶囊宽度：
     *  列数 = min(选项数, 6)，每行严丝合缝铺满容器，左右对齐；
     *  与文字长度无关，超长文字靠跑马灯，短文字居中。
     * 返回的是每个胶囊的内容宽度（不含 item margin）。
     */
    private int computeUniformChipW(android.widget.TextView sample) {
        if (mItems.isEmpty() || sample == null) return 0;
        java.util.List<String> names = new java.util.ArrayList<>();
        for (Episode e : mItems) {
            String nm = e == null ? null : e.getDisplayName();
            names.add(nm == null ? "" : nm);
        }
        int padH = sample.getPaddingLeft() + sample.getPaddingRight();
        // 用容器真实内容宽度：getWidth 已含 paddingStart/End，需要减掉才是内容区。
        int avail;
        if (hostRv != null && hostRv.getWidth() > 0) {
            avail = hostRv.getWidth() - hostRv.getPaddingStart() - hostRv.getPaddingEnd();
        } else {
            // 未测量兜底：屏宽 - 容器 padding(12dp*2)
            avail = com.fongmi.android.tv.utils.ResUtil.getScreenWidth()
                    - com.fongmi.android.tv.utils.ResUtil.dp2px(24);
        }
        if (avail <= 0) avail = com.fongmi.android.tv.utils.ResUtil.getScreenWidth() * 3 / 4;
        return com.fongmi.android.tv.ui.dialog.ChipWidthHelper.uniformTight(
                names, new android.text.TextPaint(sample.getPaint()), padH,
                avail, com.fongmi.android.tv.utils.ResUtil.dp2px(3) * 2,
                com.fongmi.android.tv.utils.ResUtil.dp2px(48), 6,
                com.fongmi.android.tv.utils.ResUtil.dp2px(44));
    }
    public int getPosition() {
        for (int i = 0; i < mItems.size(); i++) if (mItems.get(i).isSelected()) return i;
        return 0;
    }

    public int getPosition(Episode item) {
        return mItems.indexOf(item);
    }

    public Episode getActivated() {
        if (mItems.isEmpty()) return null;
        int pos = getPosition();
        if (pos < 0 || pos >= mItems.size()) pos = 0;
        return mItems.get(pos);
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
        // 换源集数变少时 RecyclerView 会复用旧 holder 而不触发 onCreateViewHolder，
        // 导致 computeUniformChipW 从未执行、宽度一直是旧值/0。这里用已在屏的 chip
        // 作为样本补算一次，确保等宽逻辑始终基于当前数据集。
        if (autoWidth && uniformChipW <= 0 && !mItems.isEmpty()) {
            android.view.View v = holder.itemView;
            if (v instanceof android.view.ViewGroup) {
                android.view.View child = ((android.view.ViewGroup) v).getChildAt(0);
                if (child instanceof android.widget.TextView) {
                    int w = computeUniformChipW((android.widget.TextView) child);
                    if (w > 0) uniformChipW = w;
                }
            }
        }
        holder.applyChipWidth(uniformChipW); // 0 表示铺不满 -> holder 走自适应
        holder.initView(mItems.get(position));
    }

        /** 选集格子压低高度：ChipThemeHelper.apply(8f) 会把垂直 padding 设成 8dp，这里收窄到 5dp（左右不动）。 */
    private void shrinkEpisodeHeight(android.widget.TextView text) {
        int left = text.getPaddingLeft();
        int right = text.getPaddingRight();
        int v = com.fongmi.android.tv.utils.ResUtil.dp2px(5);
        text.setPadding(left, v, right, v);
    }

    @NonNull
    @Override
    public BaseEpisodeHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == ViewType.HORI) {
            AdapterEpisodeHoriBinding binding = AdapterEpisodeHoriBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
            if (detailMode) {
                com.fongmi.android.tv.ui.dialog.ChipThemeHelper.apply(binding.text, 8f);
                shrinkEpisodeHeight(binding.text);
            }
            return new EpisodeHoriHolder(binding, listener);
        } else {
            AdapterEpisodeGridBinding binding = AdapterEpisodeGridBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
            // 弹窗内跟随弹窗风格；详情页/非弹窗才跟随「胶囊背景」(chip_style)
            if (dialogMode) com.fongmi.android.tv.ui.dialog.BaseBottomSheetDialog.applyChip(binding.text);
            else if (autoWidth) com.fongmi.android.tv.ui.dialog.ChipThemeHelper.apply(binding.text, 8f, false);
            else com.fongmi.android.tv.ui.dialog.ChipThemeHelper.apply(binding.text, 8f);
            if (!dialogMode) shrinkEpisodeHeight(binding.text);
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