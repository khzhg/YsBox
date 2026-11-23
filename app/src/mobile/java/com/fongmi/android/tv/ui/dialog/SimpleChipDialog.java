package com.fongmi.android.tv.ui.dialog;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.DialogSimpleChipBinding;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.flexbox.FlexWrap;
import com.google.android.flexbox.FlexboxLayoutManager;

import java.util.ArrayList;
import java.util.List;

/**
 * 通用胶囊选择弹窗：线路 / 画质等短列表共用。
 * 视觉与筛选弹窗（FilterDialog）一致：底部弹层 + 标题 + 等宽胶囊自动换行。
 */
public class SimpleChipDialog extends BaseBottomSheetDialog {

    /** 一项：显示文字 + 是否当前选中 */
    public static class Item {
        public final String name;
        public final boolean selected;

        public Item(String name, boolean selected) {
            this.name = name;
            this.selected = selected;
        }
    }

    public interface OnPick {
        void onPick(int index);
    }

    private final List<Item> items = new ArrayList<>();
    private String title = "";
    private OnPick onPick;
    private DialogSimpleChipBinding binding;

    public static SimpleChipDialog create() {
        return new SimpleChipDialog();
    }

    public SimpleChipDialog setTitle(String t) {
        this.title = t == null ? "" : t;
        return this;
    }

    public SimpleChipDialog setItems(List<Item> list) {
        items.clear();
        if (list != null) items.addAll(list);
        return this;
    }

    public SimpleChipDialog setOnPick(OnPick p) {
        this.onPick = p;
        return this;
    }

    @NonNull
    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return binding = DialogSimpleChipBinding.inflate(inflater, container, false);
    }

    @Override
    protected void initView() {
        binding.title.setText(title);
        binding.title.setVisibility(title.isEmpty() ? View.GONE : View.VISIBLE);
        FlexboxLayoutManager lm = new FlexboxLayoutManager(requireContext());
        lm.setFlexWrap(FlexWrap.WRAP);
        binding.recycler.setLayoutManager(lm);
        binding.recycler.setHasFixedSize(true);
        binding.recycler.setItemAnimator(null);
        binding.recycler.setAdapter(new ChipAdapter());
    }

    /**
     * 优先 4 列：宽度不够放满 4 列时退回 3 列。
     * chipW 是视图总宽（含 12dp*2 内边距），只扣外边距与 2dp 缓冲防抖动。
     */
    private int chipWidth() {
        int avail = ResUtil.getScreenWidth() - ResUtil.dp2px(40);
        int margin = ResUtil.dp2px(4) * 2;
        int minChip = ResUtil.dp2px(44);
        // 等分列宽：优先 4 列，窄到不可读时退 3 / 2 列。满行两端必然对齐。
        int cols = 4;
        if (avail / cols < minChip + margin) cols = 3;
        if (avail / cols < minChip + margin) cols = 2;
        return Math.max(minChip, (avail / cols) - margin);
    }

    private class ChipAdapter extends RecyclerView.Adapter<ChipAdapter.VH> {

        private final int width = chipWidth();

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            TextView tv = new TextView(parent.getContext());
            ChipThemeHelper.applyDialog(tv, 8f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    width, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginStart(ResUtil.dp2px(4));
            lp.setMarginEnd(ResUtil.dp2px(4));
            lp.bottomMargin = ResUtil.dp2px(8);
            tv.setLayoutParams(lp);
            return new VH(tv);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            Item item = items.get(position);
            holder.tv.setText(item.name);
            holder.tv.setSelected(item.selected);
            holder.tv.setOnClickListener(v -> {
                int pos = holder.getBindingAdapterPosition();
                if (pos == RecyclerView.NO_POSITION) return;
                if (onPick != null) onPick.onPick(pos);
                dismissAllowingStateLoss();
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final TextView tv;

            VH(@NonNull TextView tv) {
                super(tv);
                this.tv = tv;
            }
        }
    }
}