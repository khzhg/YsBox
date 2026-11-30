package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.bean.Filter;
import com.fongmi.android.tv.bean.Value;
import com.fongmi.android.tv.databinding.AdapterValueBinding;
import com.fongmi.android.tv.impl.FilterListener;

import java.util.List;

public class ValueAdapter extends RecyclerView.Adapter<ValueAdapter.ViewHolder> {

    private final FilterListener listener;
    private final List<Value> mItems;
    private final String mKey;
    private final boolean dialogMode;
    private final int chipW;

    public ValueAdapter(FilterListener listener, Filter filter) {
        this(listener, filter, false, 0);
    }
    public ValueAdapter(FilterListener listener, Filter filter, boolean dialogMode) {
        this(listener, filter, dialogMode, 0);
    }
    public ValueAdapter(FilterListener listener, Filter filter, boolean dialogMode, int chipW) {
        this.listener = listener;
        this.mItems = filter.getValue();
        this.mKey = filter.getKey();
        this.dialogMode = dialogMode;
        this.chipW = chipW;
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        AdapterValueBinding binding = AdapterValueBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
        // 弹窗内跟随弹窗风格；非弹窗(如筛选栏展开)才跟随「胶囊背景」
        if (dialogMode) com.fongmi.android.tv.ui.dialog.BaseBottomSheetDialog.applyChip(binding.text);
        else com.fongmi.android.tv.ui.dialog.ChipThemeHelper.apply(binding.text, 8f);
        // 弹窗内等宽对齐 + 上下留白：与分类胶囊（TypeAllDialog）完全一致，
        // 上下 4dp 让胶囊行间有呼吸空间，不再上下贴紧（图4）。
        if (dialogMode) {
            android.view.ViewGroup.MarginLayoutParams lp = (android.view.ViewGroup.MarginLayoutParams) binding.text.getLayoutParams();
            int vGap = com.fongmi.android.tv.utils.ResUtil.dp2px(4);
            lp.topMargin = vGap;
            lp.bottomMargin = vGap;
            if (chipW > 0) lp.width = chipW;
            binding.text.setLayoutParams(lp);
        }
        return new ViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Value item = mItems.get(position);
        holder.binding.text.setText(item.getN());
        com.fongmi.android.tv.ui.dialog.ChipThemeHelper.select(holder.binding.text, item.isSelected());
        holder.binding.text.setOnClickListener(v -> onItemClick(item));
    }

    private void onItemClick(Value value) {
        for (Value item : mItems) item.setSelected(value);
        notifyItemRangeChanged(0, getItemCount());
        listener.setFilter(mKey, value);
    }

    public class ViewHolder extends RecyclerView.ViewHolder {

        private final AdapterValueBinding binding;

        ViewHolder(@NonNull AdapterValueBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}