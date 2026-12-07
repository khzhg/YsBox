package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.util.TypedValue;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;

import androidx.activity.ComponentDialog;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.WindowCompat;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.Util;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

public abstract class BaseBottomSheetDialog extends BottomSheetDialogFragment {

    private final OnBackPressedCallback backCallback = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            onBackInvoked();
        }
    };

    protected abstract ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container);

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        dialog.setOnShowListener(d -> {
            setSheet(dialog);
            // 首次测量时 RecyclerView 可能还未填充数据，post 到下一帧按真实内容重新夹取高度，
            // 避免贴底弹窗只露出标题+第一行（收藏列表显示不全）。
            if (dialog.getWindow() != null && dialog.getWindow().getDecorView() != null)
                dialog.getWindow().getDecorView().post(() -> {
                    if (!isAdded() || getContext() == null) return;
                    FrameLayout sh = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
                    if (sh == null) return;
                    setHeight(sh, getMaxHeight());
                    // RecyclerView 需两帧才完成 measure+布局，再补一次，确保内容少时也贴合真实高度
                    sh.post(() -> { if (isAdded()) setHeight(sh, getMaxHeight()); });
                });
        });
        Window window = dialog.getWindow();
        if (window == null) return dialog;
        // 弹窗主题的 android:windowBackground 是「卡片」drawable，而 BottomSheet 窗口是全屏的，
        // 直接沿用会把卡片铺满整个屏幕（描边贴屏幕边、上方留一大块空白）。改为透明窗口，
        // 卡片背景在 setBehavior() 里画到实际的 sheet 上，让外观只包住内容。
        window.setBackgroundDrawableResource(android.R.color.transparent);
        if (stableOverlay()) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND | WindowManager.LayoutParams.FLAG_FULLSCREEN);
            window.setDimAmount(0f);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
            WindowCompat.setDecorFitsSystemWindows(window, true);
        } else {
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            if (Util.isFullscreen(getActivity())) window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        }
        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return getBinding(inflater, container).getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        setupBackDispatcher();
        initView();
        initEvent();
        // 有些子类（如 MusicOptionsDialog）自己完全接管了 item 胶囊样式，
        // 基类的自动套壳会把它们的描边背景覆盖掉，这里允许跳过。
        if (!skipAutoChipStyling()) applyDialogChips(view);
    }
    /** 子类自行管理所有胶囊样式时返回 true，跳过基类自动 applyDialogChips（避免覆盖自定义描边）。 */
    protected boolean skipAutoChipStyling() { return false; }
    /** Single entry for dialog chip styling. All dialog option views must go through here. */
    public static void applyChip(android.widget.TextView v) {
        if (v != null) ChipThemeHelper.applyDialog(v, 8f);
    }
    /** Batch entry: all dialog chip groups go through the same styling entry. */
    public static void applyChips(java.util.List<? extends android.widget.TextView> views, float radiusDp) {
        if (views == null) return;
        for (android.widget.TextView v : views) if (v != null) ChipThemeHelper.applyDialog(v, radiusDp);
    }
    private void applyDialogChips(View v) {
        if (v instanceof android.widget.TextView && v.getId() == com.fongmi.android.tv.R.id.text) {
            applyChip((android.widget.TextView) v);
        } else if (v instanceof com.google.android.material.chip.Chip) {
            applyChip((android.widget.TextView) v);
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) applyDialogChips(g.getChildAt(i));
        }
    }

    protected void initView() {
    }

    protected void initEvent() {
    }

    protected void onBackInvoked() {
    }

    protected final void setBackCallbackEnabled(boolean enabled) {
        backCallback.setEnabled(enabled);
    }

    protected int getMaxHeight() {
        return 0;
    }

    protected boolean transparent() {
        return false;
    }

    protected boolean stableOverlay() {
        return false;
    }

    private void setSheet(BottomSheetDialog dialog) {
        if (!isAdded() || getContext() == null) return;
        setBehavior(dialog);
    }

    @Override
    public int getTheme() {
        // BottomSheetDialogFragment 的主题必须携带 bottomSheetStyle（白底/圆角），
        // MaterialAlertDialog 系 overlay 缺少该属性，会导致 sheet 无背景（弹窗透明）。
        return com.fongmi.android.tv.ui.dialog.DialogThemeHelper.getSheetOverlay();
    }

    protected void setBehavior(BottomSheetDialog dialog) {
        FrameLayout sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (sheet == null) return;
        setHeight(sheet, getMaxHeight());
        applySheetBehavior(sheet);
        if (transparent()) {
            int color = ResUtil.getColor(R.color.transparent);
            sheet.setBackgroundColor(color);
            if (sheet.getParent() instanceof View) ((View) sheet.getParent()).setBackgroundColor(color);
            Window window = dialog.getWindow();
            if (window != null) window.setBackgroundDrawableResource(android.R.color.transparent);
        }
        else {
            // 按当前弹窗风格渲染 sheet 表面：解析主题的 dialogSurface（9 种风格各自的
            // 背景 drawable，渐变风格即渐变描边卡），与裸弹窗（切换线路等）外观完全同源。
            // transparent() 子类（QuickSearch 等）自绘表面，不在此覆盖。
            try {
                TypedValue tv = new TypedValue();
                // getTheme() 返回的是 ThemeOverlay.FongMi.Sheet.* 这层 overlay，它只定义了
                // bottomSheetStyle / colorSurface，没有 dialogSurface —— 直接 resolve 会失败，
                // surface 为 null 于是 sheet 完全没背景，表现为「渐变风格弹窗是透明的」。
                // 所以先用当前 Activity 主题解析（Activity 主题才是 Theme.App.DialogXxx，带 dialogSurface），
                // 解析不到再退回按弹窗风格直接取 dialogBackgroundRes() 同源背景。
                android.content.Context actCtx = getActivity() != null ? getActivity() : requireContext();
                boolean resolved = actCtx.getTheme().resolveAttribute(R.attr.dialogSurface, tv, true)
                        || requireContext().getTheme().resolveAttribute(R.attr.dialogSurface, tv, true);
                android.graphics.drawable.Drawable surface = null;
                if (resolved) {
                    surface = androidx.core.content.ContextCompat.getDrawable(requireContext(), tv.resourceId != 0 ? tv.resourceId : tv.data);
                }
                if (surface == null) {
                    // 兜底：按当前弹窗风格取与裸弹窗完全同源的背景（渐变档即渐变描边卡）
                    int res = DialogThemeHelper.dialogBackgroundRes();
                    if (res != 0) surface = androidx.core.content.ContextCompat.getDrawable(requireContext(), res);
                }
                if (surface != null) {
                        // 面板外侧统一加 1.5dp 描边（强调色），保证所有风格（含霓虹/原始无描边档）
                        // 的贴底弹窗都有清晰边界；内层 surface 保持各自底色/渐变/圆角不变。
                        float density = getResources().getDisplayMetrics().density;
                        int sw = Math.max(1, Math.round(1.5f * density));
                        int border = DialogThemeHelper.accent(requireContext());
                        android.graphics.drawable.GradientDrawable stroke = new android.graphics.drawable.GradientDrawable();
                        stroke.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
                        stroke.setCornerRadius(20f * density);
                        stroke.setColor(android.graphics.Color.TRANSPARENT);
                        stroke.setStroke(sw, border);
                        android.graphics.drawable.Drawable[] layers = new android.graphics.drawable.Drawable[]{
                                surface, stroke
                        };
                        android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(layers);
                        sheet.setBackground(ld);
                }
            } catch (Exception e) {
                // 兜底：主题缺 attr 时保持 getTheme() 的 bottomSheetStyle 底色，不出透明弹窗
            }
            // 浅色 sheet（纯白 / iOS / 原始）：无自定义背景的普通文字强制深色，杜绝「白底白字」。
            // 胶囊等自带背景的 TextView 跳过，其文字色由 ChipThemeHelper 按自身底色决定。
            if (DialogThemeHelper.isLightStyle()) applyLightText(sheet);
        }
    }
    private void applyLightText(View v) {
        if (v instanceof android.widget.TextView && v.getBackground() == null) {
            ((android.widget.TextView) v).setTextColor(DialogThemeHelper.lightTextColor());
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) applyLightText(g.getChildAt(i));
        }
    }

    private void setHeight(FrameLayout sheet, int maxHeight) {
        if (maxHeight <= 0) return;
        ViewGroup.LayoutParams lp = sheet.getLayoutParams();
        // ★ 关键：measure() 会受当前 lp.height 约束。若上一次已把高度固定成偏小值
        //（onShow 首帧 RecyclerView 尚未填数据），这里直接测只会一直返回那个小值，弹窗被锁死显示不全。
        // 先恢复 WRAP_CONTENT 测真实内容高度，再夹取到 max，内容少时也能贴合。
        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        sheet.setLayoutParams(lp);
        int contentH = measureContentHeight(sheet);
        int h = Math.min(contentH, maxHeight);
        lp.height = h;
        sheet.setLayoutParams(lp);
    }
    /** 测量 sheet 内容自然高度（含 padding），用于「自适应但封顶」 */
    private int measureContentHeight(FrameLayout sheet) {
        int w = sheet.getWidth() > 0 ? sheet.getWidth() : getResources().getDisplayMetrics().widthPixels;
        int ws = View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY);
        int us = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        sheet.measure(ws, us);
        return sheet.getMeasuredHeight();
    }

    private void applySheetBehavior(FrameLayout sheet) {
        BottomSheetBehavior<FrameLayout> behavior = BottomSheetBehavior.from(sheet);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        behavior.setSkipCollapsed(true);
    }

    private void setupBackDispatcher() {
        if (requireDialog() instanceof ComponentDialog dialog) dialog.getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), backCallback);
    }

    @Override
    public void onDestroyView() {
        backCallback.setEnabled(false);
        super.onDestroyView();
    }
}
