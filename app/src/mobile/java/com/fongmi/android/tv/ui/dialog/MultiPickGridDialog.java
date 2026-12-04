package com.fongmi.android.tv.ui.dialog;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.DialogMultiPickGridBinding;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.ArrayList;
import java.util.List;

/** 网格多选弹窗：至少 2 列，支持多选/全选/反选，确定后回传选中的下标集合。 */
public class MultiPickGridDialog extends BaseBottomSheetDialog {

    public interface OnConfirm {
        void onConfirm(List<Integer> selected);
    }

    /** 重置回调：清空所有自定义分类后通知宿主刷新 */
    public interface OnReset {
        void onReset();
    }

    private DialogMultiPickGridBinding binding;
    private final List<String> names = new ArrayList<>();
    private final List<Boolean> checked = new ArrayList<>();
    private String title = "";
    private OnConfirm onConfirm;
    private OnReset onReset;

    public static MultiPickGridDialog create() {
        return new MultiPickGridDialog();
    }

    public MultiPickGridDialog setTitle(String t) {
        this.title = t == null ? "" : t;
        return this;
    }

    public MultiPickGridDialog setItems(List<String> list, List<Boolean> initialChecked) {
        names.clear();
        checked.clear();
        if (list != null) names.addAll(list);
        for (int i = 0; i < names.size(); i++) {
            checked.add(initialChecked != null && i < initialChecked.size() && Boolean.TRUE.equals(initialChecked.get(i)));
        }
        return this;
    }

    public MultiPickGridDialog setOnConfirm(OnConfirm cb) {
        this.onConfirm = cb;
        return this;
    }

    public MultiPickGridDialog setOnReset(OnReset cb) {
        this.onReset = cb;
        return this;
    }

    @NonNull
    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        binding = DialogMultiPickGridBinding.inflate(inflater, container, false);
        // inflate 后立刻固定内容区高度为 65% 屏高（再减去导航栏），保证基类 setHeight 测量时
        // weight 已生效、底部按钮不会被挤出可视区或被导航栏遮住。
        int nav = navBarHeightStatic(inflater.getContext());
        int h = (int) (ResUtil.getScreenHeight() * 0.65f) - nav;
        ViewGroup.LayoutParams rlp = binding.getRoot().getLayoutParams();
        if (rlp == null) rlp = new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h);
        rlp.height = h;
        binding.getRoot().setLayoutParams(rlp);
        return binding;
    }

    /** 弹窗最高占屏幕 65%（减去导航栏），避免源多时撑满屏把底部按钮挤出可视区 */
    @Override
    protected int getMaxHeight() {
        return (int) (ResUtil.getScreenHeight() * 0.65f) - navBarHeight();
    }

    /** 自适应列数：屏宽每 150dp 一列，最少 2 列 */
    private int columns() {
        int dp = (int) (ResUtil.getScreenWidth() / requireContext().getResources().getDisplayMetrics().density);
        return Math.max(2, dp / 150);
    }

    @Override
    protected void initView() {
        binding.title.setText(title);
        binding.title.setVisibility(title.isEmpty() ? View.GONE : View.VISIBLE);
        // 底部按钮走弹窗统一胶囊风格（跟随主题强调色，如紫色），不再写死白色+sd_chip_bg
        BaseBottomSheetDialog.applyChips(java.util.Arrays.asList(
                binding.btnSelectAll, binding.btnInvert, binding.btnReset, binding.btnOk), 8f);

        GridLayoutManager lm = new GridLayoutManager(requireContext(), columns());
        binding.recycler.setLayoutManager(lm);
        binding.recycler.setHasFixedSize(true);
        binding.recycler.setItemAnimator(null);
        binding.recycler.setAdapter(new ItemAdapter());

        binding.btnSelectAll.setOnClickListener(v -> {
            for (int i = 0; i < checked.size(); i++) checked.set(i, true);
            binding.recycler.getAdapter().notifyDataSetChanged();
        });
        binding.btnInvert.setOnClickListener(v -> {
            for (int i = 0; i < checked.size(); i++) checked.set(i, !checked.get(i));
            binding.recycler.getAdapter().notifyDataSetChanged();
        });
        binding.btnOk.setOnClickListener(v -> {
            List<Integer> selected = new ArrayList<>();
            for (int i = 0; i < checked.size(); i++) if (checked.get(i)) selected.add(i);
            if (onConfirm != null) onConfirm.onConfirm(selected);
            dismissAllowingStateLoss();
        });
        binding.btnReset.setOnClickListener(v -> {
            for (int i = 0; i < checked.size(); i++) checked.set(i, false);
            binding.recycler.getAdapter().notifyDataSetChanged();
            com.fongmi.android.tv.utils.SiteKindOverride.clearAll();
            if (onReset != null) onReset.onReset();
            com.fongmi.android.tv.utils.Notify.show("已重置全部分类");
        });
    }

    /** 导航栏高度（用于底部避让） */
    private int navBarHeight() {
        return navBarHeightStatic(getContext());
    }

    private static int navBarHeightStatic(android.content.Context ctx) {
        if (ctx == null) return 0;
        try {
            android.content.res.Resources res = ctx.getResources();
            int id = res.getIdentifier("navigation_bar_height", "dimen", "android");
            if (id > 0) return res.getDimensionPixelSize(id);
        } catch (Throwable ignored) {
            com.fongmi.android.tv.utils.SilentCatch.on(ignored);
        }
        return 0;
    }

    private class ItemAdapter extends RecyclerView.Adapter<VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            TextView tv = new TextView(parent.getContext());
            BaseBottomSheetDialog.applyChip(tv);
            tv.setMaxLines(2);
            tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            int m = ResUtil.dp2px(4);
            lp.setMargins(m, m, m, m);
            tv.setLayoutParams(lp);
            return new VH(tv);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            holder.tv.setText(names.get(position));
            holder.tv.setActivated(checked.get(position));
            holder.tv.setOnClickListener(v -> {
                int pos = holder.getBindingAdapterPosition();
                if (pos == RecyclerView.NO_POSITION) return;
                checked.set(pos, !checked.get(pos));
                holder.tv.setActivated(checked.get(pos));
            });
        }

        @Override
        public int getItemCount() {
            return names.size();
        }
    }

    private static class VH extends RecyclerView.ViewHolder {
        final TextView tv;
        VH(@NonNull TextView tv) {
            super(tv);
            this.tv = tv;
        }
    }
}