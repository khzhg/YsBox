package com.fongmi.android.tv.ui.dialog;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.android.flexbox.FlexWrap;
import com.google.android.flexbox.FlexboxLayoutManager;
import com.fongmi.android.tv.utils.ResUtil;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;
import com.google.android.material.textview.MaterialTextView;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogTypeAllBinding;
import java.util.List;

/**
 * 全部分类：与筛选面板完全同款的 BottomSheet 胶囊流。
 * 复用筛选 chip（adapter_value/shape_accent/14sp），选中态 chip 填充主题色。
 */
public class TypeAllDialog extends BaseBottomSheetDialog {
    private DialogTypeAllBinding binding;
    private List<TypeAllBean> items;
    private int selected = -1;
    private Listener listener;

    public interface Listener {
        void onTypeAllPick(int position);
    }

    public static class TypeAllBean {
        private final String id;
        private final String name;
        public TypeAllBean(String id, String name) {
            this.id = id;
            this.name = name;
        }
        public String getId() {
            return id;
        }
        public String getName() {
            return name;
        }
    }

    public static TypeAllDialog create() {
        return new TypeAllDialog();
    }

    public TypeAllDialog items(List<TypeAllBean> items) {
        this.items = items;
        return this;
    }

    public TypeAllDialog selected(int selected) {
        this.selected = selected;
        return this;
    }

    public TypeAllDialog listener(Listener listener) {
        this.listener = listener;
        return this;
    }

    /** 与 FilterDialog 一致的 Fragment 宿主入口：走 childFragmentManager，防重复弹窗。 */
    public void show(androidx.fragment.app.Fragment fragment) {
        for (androidx.fragment.app.Fragment f : fragment.getChildFragmentManager().getFragments()) if (f instanceof TypeAllDialog) return;
        show(fragment.getChildFragmentManager(), null);
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return binding = DialogTypeAllBinding.inflate(inflater, container, false);
    }

    /**
     * 限制分类弹窗最大高度：原实现返回 0 = 不限制，分类多时一屏塞 20 多行，
     * 既难找也不美观。现统一为屏高 50%，超出部分内部滚动。
     */
    @Override
    protected int getMaxHeight() {
        try {
            // 与播放器设置弹窗（音频/弹幕/倍速/字幕/画面/控制面板）保持一致：屏高 50%
            return ResUtil.getScreenHeight() / 2;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    @Override
    protected void initView() {
        // 与筛选面板同款胶囊流：紧凑排列、自动换行，杜绝纵向长列表
        FlexboxLayoutManager lm = new FlexboxLayoutManager(getContext());
        lm.setFlexWrap(FlexWrap.WRAP);
        binding.recycler.setLayoutManager(lm);
        // 同步按可用宽度算统一胶囊宽（等宽左右对齐，同选集弹窗）；不做 post/二次布局，避免 Flexbox 测量期崩溃
        chipW = computeChipWidth(ResUtil.getScreenWidth() - ResUtil.dp2px(40));
        binding.recycler.setAdapter(new ChipAdapter());
    }

    private int chipW = 0;

    /**
     * 与「选集胶囊」完全同一套算法：先由最宽文字反推每行能放几个，再拉伸铺满。
     * 好处是列数由内容自适应——文字少的分类能多排几列，文字多的自动少几列，
     * 从而「尽量不出现滚动」，同时满行仍然左右两端对齐。
     */
    private int computeChipWidth(int avail) {
        MaterialTextView sample = new MaterialTextView(requireContext());
        sample.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f);
        ChipThemeHelper.applyDialog(sample, 8f);
        android.text.TextPaint paint = new android.text.TextPaint(sample.getPaint());
        int maxText = 0;
        if (items != null) for (TypeAllBean b : items) {
            String nm = (b == null || b.getName() == null) ? "" : b.getName();
            maxText = Math.max(maxText, (int) Math.ceil(paint.measureText(nm)));
        }
        int padH = sample.getPaddingLeft() + sample.getPaddingRight();
        int minChip = ResUtil.dp2px(44);
        int margin = ResUtil.dp2px(4) * 2;
        if (avail <= 0) return Math.max(minChip, maxText + padH);
        // 基准宽 = 最宽文字 + 内边距（保证文字放得下，不触发滚动）
        int baseChip = Math.max(minChip, maxText + padH);
        // 一行最多放几个：由屏幕宽度决定，上限 8
        int n = Math.max(1, Math.min(8, avail / Math.max(1, baseChip + margin)));
        // 拉伸铺满：n 个胶囊 + n 份间距 = 整行宽，满行两端对齐
        return Math.max(minChip, (avail / n) - margin);
    }

    private class ChipAdapter extends RecyclerView.Adapter<VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            MaterialTextView chip = (MaterialTextView) LayoutInflater.from(parent.getContext()).inflate(R.layout.adapter_value, parent, false);
            ChipThemeHelper.applyDialog(chip, 8f);
            // 文字规格对齐设置页分组标题「播放行为」：14sp + 常规字重 + 60% 白
            ChipThemeHelper.applyGroupHeaderTextStyle(chip);
            return new VH(chip);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) holder.chip.getLayoutParams();
            lp.topMargin = lp.bottomMargin = ResUtil.dp2px(4);
            if (chipW > 0) lp.width = chipW; // 统一宽度 -> 左右严格对齐
            holder.chip.setLayoutParams(lp);
            holder.chip.setText(items.get(position).getName());
            ChipThemeHelper.select(holder.chip, position == selected);
            // 不能捕获 position：列表变化后 position 会失效，点击会选错项/越界。
            // 用 holder.getBindingAdapterPosition() 在点击时实时取位置。
            holder.chip.setOnClickListener(v -> {
                int pos = holder.getBindingAdapterPosition();
                if (pos == RecyclerView.NO_POSITION || items == null || pos >= items.size()) return;
                selected = pos;
                notifyDataSetChanged();
                if (listener != null) listener.onTypeAllPick(pos);
            });
        }

        @Override
        public int getItemCount() {
            return items == null ? 0 : items.size();
        }
    }

    private static class VH extends RecyclerView.ViewHolder {
        final MaterialTextView chip;
        VH(MaterialTextView chip) {
            super(chip);
            this.chip = chip;
        }
    }
}