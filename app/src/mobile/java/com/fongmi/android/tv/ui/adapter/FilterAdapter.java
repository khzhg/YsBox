package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.bean.Filter;
import com.fongmi.android.tv.databinding.AdapterFilterBinding;
import com.fongmi.android.tv.impl.FilterListener;
import com.fongmi.android.tv.ui.dialog.ChipThemeHelper;
import com.fongmi.android.tv.ui.dialog.DialogThemeHelper;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.textview.MaterialTextView;
import com.google.android.flexbox.FlexWrap;
import com.google.android.flexbox.FlexboxLayoutManager;

import java.util.List;

public class FilterAdapter extends RecyclerView.Adapter<FilterAdapter.ViewHolder> {

    private final FilterListener listener;
    private final List<Filter> mItems;
    private final boolean dialogMode;

    public FilterAdapter(FilterListener listener, List<Filter> items) {
        this(listener, items, false);
    }

    public FilterAdapter(FilterListener listener, List<Filter> items, boolean dialogMode) {
        this.listener = listener;
        this.mItems = items;
        this.dialogMode = dialogMode;
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(AdapterFilterBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Filter item = mItems.get(position);
        // 左侧分组标签：类型 / 地区 / 语言 / 年份 ...
        holder.binding.label.setText(item.getName());
        holder.binding.label.setTextColor(DialogThemeHelper.accent(holder.itemView.getContext()));
        // 右侧胶囊多行自动换行，等宽对齐（与全部分类弹窗同款算法）
        holder.binding.recycler.setHasFixedSize(true);
        holder.binding.recycler.setItemAnimator(null);
        FlexboxLayoutManager lm = new FlexboxLayoutManager(holder.itemView.getContext());
        lm.setFlexWrap(FlexWrap.WRAP);
        holder.binding.recycler.setLayoutManager(lm);
        int chipW = dialogMode ? computeChipWidth(item, holder) : 0;
        holder.binding.recycler.setAdapter(new ValueAdapter(listener, item, dialogMode, chipW));
    }

    /** 由最宽文字 + 可用宽度算出统一胶囊宽：每组等宽左右对齐 */
    private int computeChipWidth(Filter item, ViewHolder holder) {
        android.content.Context ctx = holder.itemView.getContext();
        MaterialTextView sample = new MaterialTextView(ctx);
        sample.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f);
        ChipThemeHelper.applyDialog(sample, 8f);
        android.text.TextPaint paint = new android.text.TextPaint(sample.getPaint());
        int maxText = 0;
        var vals = item.getValue();
        if (vals != null) for (var v : vals) {
            String nm = (v == null || v.getN() == null) ? "" : v.getN();
            maxText = Math.max(maxText, (int) Math.ceil(paint.measureText(nm)));
        }
        int padH = sample.getPaddingLeft() + sample.getPaddingRight();
        int minChip = ResUtil.dp2px(44);
        int margin = ResUtil.dp2px(4) * 2;
        // 可用宽度 = 屏幕宽 - 弹窗外边距(20dp*2) - 标签列(40dp + 6dp 右边距)
        int avail = ResUtil.getScreenWidth() - ResUtil.dp2px(40) - ResUtil.dp2px(46);
        if (avail <= 0) return Math.max(minChip, maxText + padH);
        // 与选集胶囊同一套：基准宽 = 最宽文字 + 内边距，据此反推每行能放几个，
        // 再拉伸铺满。列数随内容自适应，尽量避免文字滚动，满行两端仍然对齐。
        int baseChip = Math.max(minChip, maxText + padH);
        int n = Math.max(1, Math.min(8, avail / Math.max(1, baseChip + margin)));
        return Math.max(minChip, (avail / n) - margin);
    }

    public class ViewHolder extends RecyclerView.ViewHolder {

        private final AdapterFilterBinding binding;

        ViewHolder(@NonNull AdapterFilterBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}