package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.os.Bundle;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public abstract class BaseAlertDialog extends DialogFragment {

    protected abstract ViewBinding getBinding();

    protected abstract MaterialAlertDialogBuilder getBuilder();

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog dialog = getBuilder().create();
        initView();
        initEvent();
        return dialog;
    }

    /**
     * 统一：将弹窗内容包进可滚动容器，内容超高时可上下滑动，最高 70% 屏幕。
     * MaterialAlertDialogBuilder.setView() 的内容会进 android.R.id.custom 这个 FrameLayout。
     */
    protected void wrapCustomViewInScroll(Dialog dialog) {
        try {
            if (dialog == null) return;
            android.widget.FrameLayout custom = dialog.findViewById(android.R.id.custom);
            if (custom == null || custom.getChildCount() == 0) return;
            android.view.View child = custom.getChildAt(0);
            if (child instanceof android.widget.ScrollView || child instanceof androidx.core.widget.NestedScrollView
                    || containsScrollable(child)) return;
            android.view.ViewGroup parent = (android.view.ViewGroup) child.getParent();
            if (parent != null) parent.removeView(child);
            androidx.core.widget.NestedScrollView scroll = new androidx.core.widget.NestedScrollView(dialog.getContext());
            scroll.setOverScrollMode(android.view.View.OVER_SCROLL_NEVER);
            scroll.setFillViewport(false);
            scroll.addView(child, new android.widget.FrameLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
            int max = (int) (ResUtil.getScreenHeight() * 0.7f);
            custom.addView(scroll, new android.widget.FrameLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT, max));
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
    }

    /** 内容自带滚动器（RecyclerView/ScrollView/AdapterView）则不再包外层，避免嵌套滚动冲突。 */
    private static boolean containsScrollable(android.view.View v) {
        if (v instanceof androidx.recyclerview.widget.RecyclerView
                || v instanceof android.widget.ScrollView
                || v instanceof android.widget.HorizontalScrollView
                || v instanceof android.widget.ListView
                || v instanceof android.widget.GridView
                || v instanceof android.widget.ExpandableListView) return true;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (containsScrollable(g.getChildAt(i))) return true;
            }
        }
        return false;
    }
    @Override
    public void onStart() {
        super.onStart();
        // 弹窗视图在 show() 后才 inflate，这里统一包一次可滚动容器
        if (getDialog() != null) wrapCustomViewInScroll(getDialog());
    }

    protected MaterialAlertDialogBuilder builder() {
        // 用带弹窗风格主题的 Context 建 builder：每个 Theme.App.Dialog* 已内联
        // 正确的 materialAlertDialogTheme，指向当前风格的真实 overlay（背景/圆角/语义色/按钮样式），
        // 这样所有 BaseAlertDialog 子类的 Material 弹窗都随弹窗风格统一变化。
        return DialogThemeHelper.builder(requireActivity());
    }

    /** 统一入口：弹窗内所有胶囊/选项视图的样式都必须走这里（与 BaseBottomSheetDialog 同源）。 */
    public static void applyChip(android.widget.TextView v) {
        if (v != null) ChipThemeHelper.applyDialog(v, 8f);
    }

    /** 批量入口：Chip 组 / 选项组统一走这里。 */
    public static void applyChips(java.util.List<? extends android.widget.TextView> views, float radiusDp) {
        if (views == null) return;
        for (android.widget.TextView v : views) if (v != null) ChipThemeHelper.applyDialog(v, radiusDp);
    }

    protected void initView() {
    }

    protected void initEvent() {
    }

    protected void setWidth(float factor) {
        if (getDialog() == null || getDialog().getWindow() == null) return;
        WindowManager.LayoutParams params = getDialog().getWindow().getAttributes();
        params.width = (int) (ResUtil.getScreenWidth() * factor);
        getDialog().getWindow().setAttributes(params);
    }
}
