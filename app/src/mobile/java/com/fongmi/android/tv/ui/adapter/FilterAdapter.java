package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import android.util.Log;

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

    /** 由最宽文字 + 可用宽度算出统一胶囊宽：每组等宽左右对齐。
     *  ★ 用真实屏宽 + 原生密度计算可用宽度，与 paint.measureText 同处一个像素空间，
     *    避免密度混用导致 avail 偏小、fit 算成 1（年份只排一列）。
     *  ★ 尝试日志输出实际值，直接观察 fit 计算。 */
    private int computeChipWidth(Filter item, ViewHolder holder) {
        android.content.Context ctx = holder.itemView.getContext();
        MaterialTextView sample = new MaterialTextView(ctx);
        sample.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f);
        com.fongmi.android.tv.ui.dialog.BaseBottomSheetDialog.applyChip(sample);
        java.util.List<String> names = new java.util.ArrayList<>();
        var vals = item.getValue();
        if (vals != null) for (var v : vals) names.add(v == null || v.getN() == null ? "" : v.getN());
        int padH = sample.getPaddingLeft() + sample.getPaddingRight();
        android.text.TextPaint paint = new android.text.TextPaint(sample.getPaint());
        int maxText = 0;
        for (String nm : names) maxText = Math.max(maxText, (int) Math.ceil(paint.measureText(nm)));
        float natDen = ctx.getResources().getDisplayMetrics().density;
        int avail = (int) (ResUtil.getScreenWidth() - (46 + 40) * natDen);
        int margin = ResUtil.dp2px(4) * 2;
        int minChip = ResUtil.dp2px(44);
        // 长文本组(如年份 2020-2016)只按 1 列封顶会让 cap=avail-margin 顶到整行、fit 恒为 1。
        // 项数多且文字较宽的组强制至少 2 列，cap 减半从而铺 2 列；短文本组(地区/类型)不受影响。
        String group = item.getName() == null ? "" : item.getName();
        boolean forceTwo = group.contains("年") || group.contains("年代") || group.contains("年份");
        boolean hasLongName = false;
        for (String nm : names) if (nm != null && (nm.length() > 5 || nm.indexOf('-') >= 0)) { hasLongName = true; break; }
        // 筛选分类最低 2 列：不再让短文本组（地区/类型）落成单列，全部按至少 2 列封顶宽度
        int minCols = 2;
        Log.d("FilterDialog", "chipW name=" + item.getName()
                + " screenW=" + ResUtil.getScreenWidth() + " natDen=" + natDen
                + " avail=" + avail + " maxText=" + maxText + " padH=" + padH
                + " margin=" + margin + " minChip=" + minChip + " minCols=" + minCols);
        return com.fongmi.android.tv.ui.dialog.ChipWidthHelper.uniform(
                names, paint, padH, avail, margin, minChip, 8, ResUtil.dp2px(40), minCols);
    }
    public class ViewHolder extends RecyclerView.ViewHolder {

        private final AdapterFilterBinding binding;

        ViewHolder(@NonNull AdapterFilterBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}