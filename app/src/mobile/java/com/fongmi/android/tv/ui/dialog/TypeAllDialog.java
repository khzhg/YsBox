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

    /** 由最宽文字 + 可用宽度算出统一胶囊宽：n 个刚好铺满一行 */
    private int computeChipWidth(int avail) {
        MaterialTextView sample = new MaterialTextView(requireContext());
        sample.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f);
        ChipThemeHelper.applyDialog(sample, 8f);
        android.text.TextPaint paint = new android.text.TextPaint(sample.getPaint());
        int maxText = 0;
        if (items != null) for (TypeAllBean b : items) {
            String nm = b == null || b.getName() == null ? "" : b.getName();
            maxText = Math.max(maxText, (int) Math.ceil(paint.measureText(nm)));
        }
        int padH = sample.getPaddingLeft() + sample.getPaddingRight();
        int minChip = ResUtil.dp2px(44);
        int margin = ResUtil.dp2px(4) * 2;
        // 等分列宽：cols 个胶囊 + cols 份外边距 = 容器宽，满行两端必然对齐。
        // 优先 4 列；窄到每格放不下 2 个字时退 3 列 / 2 列。
        // 文字比格子宽时由 MARQUEE 滚动显示。
        int cols = 4;
        if (avail / cols < minChip + margin) cols = 3;
        if (avail / cols < minChip + margin) cols = 2;
        return Math.max(minChip, (avail / cols) - margin);
    }

    private class ChipAdapter extends RecyclerView.Adapter<VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            MaterialTextView chip = (MaterialTextView) LayoutInflater.from(parent.getContext()).inflate(R.layout.adapter_value, parent, false);
            ChipThemeHelper.applyDialog(chip, 8f);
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
            holder.chip.setOnClickListener(v -> {
                selected = position;
                notifyDataSetChanged();
                if (listener != null) listener.onTypeAllPick(position);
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