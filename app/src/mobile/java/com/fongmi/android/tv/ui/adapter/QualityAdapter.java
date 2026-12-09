package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import com.fongmi.android.tv.R;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.databinding.AdapterQualityBinding;

public class QualityAdapter extends RecyclerView.Adapter<QualityAdapter.ViewHolder> {

    private final OnClickListener listener;
    private Result result;
    private int position;

    public QualityAdapter(OnClickListener listener) {
        this.listener = listener;
        this.result = Result.empty();
    }
    private boolean detailMode;
    /** 详情页宿主打开：chip 用深色 scrim 底，保证浅色壁纸下白字可读 */
    public QualityAdapter detailMode() {
        this.detailMode = true;
        return this;
    }

    public interface OnClickListener {

        void onItemClick(Result result);
    }

    public void addAll(Result result) {
        this.result = result;
        notifyDataSetChanged();
    }

    public int getPosition() {
        return position;
    }

    /** 当前画质数据（画质弹窗需要读取名称列表与选中项） */
    public Result getResult() {
        return result;
    }

    @Override
    public int getItemCount() {
        return result.getUrl().getValues().size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ViewHolder holder = new ViewHolder(AdapterQualityBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
        if (detailMode) {
            // 与线路/选集统一为 8dp 圆角
            com.fongmi.android.tv.ui.dialog.ChipThemeHelper.apply(holder.binding.text, 8f);
        }
        return holder;
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.binding.text.setText(result.getUrl().n(position));
        holder.binding.text.setOnClickListener(v -> onItemClick(position));
        com.fongmi.android.tv.ui.dialog.ChipThemeHelper.select(holder.binding.text, result.getUrl().getPosition() == position);
    }

    private void onItemClick(int position) {
        this.position = position;
        result.getUrl().set(position);
        listener.onItemClick(result);
        notifyItemRangeChanged(0, getItemCount());
    }

    public class ViewHolder extends RecyclerView.ViewHolder {

        private final AdapterQualityBinding binding;

        ViewHolder(@NonNull AdapterQualityBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}