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
     * 与「选集胶囊」同一套自适应算法：先量最宽文字反推每行能放几个，再拉伸铺满。
     * 列数随内容自适应，尽量避免文字滚动，满行两端对齐。
     */
    private int chipWidth() {
        int avail = ResUtil.getScreenWidth() - ResUtil.dp2px(40);
        int margin = ResUtil.dp2px(4) * 2;
        int minChip = ResUtil.dp2px(44);
        if (avail <= 0) return minChip;
        // 量最宽文字：沿用 chip 实际字号与内边距，保证「文字放得下、尽量不滚动」
        int maxText = 0;
        int padH = ResUtil.dp2px(24);
        try {
            android.widget.TextView sample = new android.widget.TextView(requireContext());
            sample.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f);
            com.fongmi.android.tv.ui.dialog.BaseBottomSheetDialog.applyChip(sample);
            padH = sample.getPaddingLeft() + sample.getPaddingRight();
            android.text.TextPaint paint = new android.text.TextPaint(sample.getPaint());
            for (Item it : items) {
                String nm = (it == null || it.name == null) ? "" : it.name;
                maxText = Math.max(maxText, (int) Math.ceil(paint.measureText(nm)));
            }
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        // 与选集胶囊同一套：由最宽文字反推每行能放几个，再拉伸铺满，
        // 列数随内容自适应，尽量避免文字滚动，满行两端对齐。
        int baseChip = Math.max(minChip, maxText + padH);
        int n = Math.max(1, Math.min(8, avail / Math.max(1, baseChip + margin)));
        return Math.max(minChip, (avail / n) - margin);
    }

    private class ChipAdapter extends RecyclerView.Adapter<ChipAdapter.VH> {

        private final int width = chipWidth();

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            TextView tv = new TextView(parent.getContext());
            com.fongmi.android.tv.ui.dialog.BaseBottomSheetDialog.applyChip(tv);
            // FlexboxLayoutManager 要求 item 的 LayoutParams 实现 FlexItem，
            // 必须用 FlexboxLayoutManager.LayoutParams（LinearLayout.LayoutParams 会 ClassCastException）
            FlexboxLayoutManager.LayoutParams lp = new FlexboxLayoutManager.LayoutParams(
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
            holder.tv.setActivated(item.selected);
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