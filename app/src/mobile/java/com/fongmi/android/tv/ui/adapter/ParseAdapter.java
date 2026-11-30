package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Parse;
import com.fongmi.android.tv.databinding.AdapterParseBinding;

import java.util.List;

public class ParseAdapter extends RecyclerView.Adapter<ParseAdapter.ViewHolder> {

    private final OnClickListener listener;
    private final List<Parse> mItems;
    private final boolean dialogChipStyle;

    public ParseAdapter(OnClickListener listener) {
        this(listener, false);
    }
    /** dialogChipStyle=true 时解析项套用与其它胶囊一致的弹窗样式(实心紫底白字选中态)。 */
    public ParseAdapter(OnClickListener listener, boolean dialogChipStyle) {
        this.mItems = VodConfig.get().getParses();
        this.listener = listener;
        this.dialogChipStyle = dialogChipStyle;
    }

    public interface OnClickListener {

        void onItemClick(Parse item);
    }

    public int getPosition() {
        for (int i = 0; i < mItems.size(); i++) if (mItems.get(i).isSelected()) return i;
        return 0;
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(AdapterParseBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Parse item = mItems.get(position);
        holder.binding.text.setText(item.getName());
        if (dialogChipStyle) {
            // 解析项与其它胶囊统一外观；选中态走 activated(applyDialog 不认 selected)。
            com.fongmi.android.tv.ui.dialog.ChipThemeHelper.applyDialog(holder.binding.text, 8f);
            holder.binding.text.setActivated(item.isSelected());
        } else {
            holder.binding.text.setSelected(item.isSelected());
        }
        holder.binding.text.setOnClickListener(v -> listener.onItemClick(item));
    }

    public class ViewHolder extends RecyclerView.ViewHolder {

        private final AdapterParseBinding binding;

        ViewHolder(@NonNull AdapterParseBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
