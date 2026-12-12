package com.fongmi.android.tv.ui.dialog;

import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.Editable;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.LinearLayoutCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.SiteHealthCheck;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.databinding.DialogSiteBinding;
import com.fongmi.android.tv.impl.SiteListener;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.setting.SiteBlockSetting;
import com.fongmi.android.tv.setting.SiteHealthStore;
import com.fongmi.android.tv.ui.adapter.SiteAdapter;
import com.fongmi.android.tv.ui.custom.CustomTextListener;
import com.fongmi.android.tv.ui.custom.SpaceItemDecoration;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.Util;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

public class SiteDialog extends BaseAlertDialog implements SiteAdapter.OnClickListener {

    private DialogSiteBinding binding;
    private SiteListener listener;
    private SiteAdapter adapter;
    private ItemTouchHelper sortTouchHelper;
    private SpaceItemDecoration itemDecoration;
    private List<String> groups;
    private String selectedGroup = "";
    private boolean search;
    private boolean change;
    private boolean block;
    private int columnCount = 1;
    private volatile boolean checking = false;

    public static SiteDialog create() {
        return new SiteDialog();
    }

    public SiteDialog search() {
        search = true;
        return this;
    }

    public SiteDialog change() {
        change = true;
        return this;
    }

    public void show(Fragment fragment) {
        show(fragment.getChildFragmentManager(), null);
        if (fragment instanceof SiteListener) listener = (SiteListener) fragment;
    }

    @Override
    protected ViewBinding getBinding() {
        // 用弹窗 overlay 主题的 inflater，保证 ?attr 语义色按当前弹窗风格解析
        return binding = DialogSiteBinding.inflate(android.view.LayoutInflater.from(DialogThemeHelper.wrapOverlay(requireContext())));
    }

    @Override
    protected MaterialAlertDialogBuilder getBuilder() {
        return builder().setView(getBinding().getRoot());
    }

    @Override
    protected void initView() {
        adapter = new SiteAdapter(this);
        groups = getGroups();
        binding.recycler.setAdapter(adapter);
        adapter.search(search).change(change);
        setColumnCount(Setting.getSiteColumn());
        setGroupView();
        filter();
        binding.recycler.setItemAnimator(null);
        binding.recycler.setHasFixedSize(true);
        attachSortTouchHelper();
        binding.recycler.post(() -> binding.recycler.scrollToPosition(0));
    }

    private void attachSortTouchHelper() {
        sortTouchHelper = new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP | ItemTouchHelper.DOWN | ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT, 0) {
            @Override
            public boolean isLongPressDragEnabled() {
                return false;
            }

            @Override
            public boolean isItemViewSwipeEnabled() {
                return false;
            }

            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder source, @NonNull RecyclerView.ViewHolder target) {
                return adapter.drag(source.getBindingAdapterPosition(), target.getBindingAdapterPosition());
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
            }
        });
        sortTouchHelper.attachToRecyclerView(binding.recycler);
    }

    @Override
protected void initEvent() {
        binding.keyword.setOnEditorActionListener((textView, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) Util.hideKeyboard(binding.keyword);
            return false;
        });
        binding.keyword.addTextChangedListener(new CustomTextListener() {
            @Override
            public void afterTextChanged(Editable s) {
                filter();
                binding.recycler.scrollToPosition(0);
            }
        });
        binding.block.setOnClickListener(this::onBlockToggle);
        binding.search.setOnClickListener(this::onColumnToggle);
        binding.checkAll.setOnClickListener(v -> onCheckAll());
    }

    /** Fragment 及弹窗视图是否仍然存活（异步回调必须判活，否则关闭弹窗后会崩溃） */
    private boolean isAlive() {
        return isAdded() && getContext() != null && binding != null;
    }

    /** 自检站点：强制实时检测全部站点（忽略 1 天缓存），并发执行并刷新圆点 */
    private void onCheckAll() {
        if (!isAlive()) return;
        if (checking) {
            com.fongmi.android.tv.utils.Notify.show("自检进行中，请稍候…");
            return;
        }
        // 强制实时：每次点击都重新检测全部站点，不再按 isCheckFresh 跳过缓存
        final java.util.List<Site> sites = new java.util.ArrayList<>(adapter.getItems());
        if (sites.isEmpty()) return;
        final int total = sites.size();
        checking = true;

        // 按钮切换为刷新图标 + 旋转动画
        binding.checkAll.setImageResource(R.drawable.ic_setting_refresh);
        try {
            Animation anim = AnimationUtils.loadAnimation(requireContext(), R.anim.selfcheck_rotate);
            binding.checkAll.startAnimation(anim);
        } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
        binding.checkAll.setEnabled(false);

        final java.util.concurrent.atomic.AtomicInteger done = new java.util.concurrent.atomic.AtomicInteger();
        final java.util.concurrent.atomic.AtomicInteger okCount = new java.util.concurrent.atomic.AtomicInteger();
        final java.util.concurrent.atomic.AtomicBoolean finished = new java.util.concurrent.atomic.AtomicBoolean(false);
        com.fongmi.android.tv.utils.Notify.show("开始自检 " + total + " 个站点…");

        // 兜底：3 分钟后无论回调是否收齐，强制恢复按钮，避免卡死在刷新态
        final android.os.Handler handler = binding.checkAll.getHandler();
        final Runnable guard = new Runnable() {
            @Override
            public void run() {
                if (finished.compareAndSet(false, true)) finishCheck(total, okCount.get());
            }
        };
        if (handler != null) handler.postDelayed(guard, 180000);

        for (final Site site : sites) {
            SiteHealthCheck.check(site, new SiteHealthCheck.Callback() {
                @Override
                public void onStep(String key, String step, boolean success, long cost) {
                    if (!isAlive()) return;
                    if ("home".equals(step) && success) okCount.incrementAndGet();
                    int pos = adapter.getItems().indexOf(site);
                    if (pos >= 0) adapter.notifyItemChanged(pos);
                }

                @Override
                public void onDone(String key) {
                    int n = done.incrementAndGet();
                    if (!isAlive()) return;
                    // 检测过程提示：每完成一个就报进度
                    if (n < total && n % 3 == 0)
                        com.fongmi.android.tv.utils.Notify.show("自检中 " + n + "/" + total + "…");
                    if (n == total && finished.compareAndSet(false, true)) {
                        if (handler != null) handler.removeCallbacks(guard);
                        finishCheck(total, okCount.get());
                    }
                }
            });
        }
    }

    /** 自检收尾：恢复 ✓ 图标、停止动画、提示完成 */
    private void finishCheck(int total, int ok) {
        checking = false;
        if (!isAlive()) return;
        App.post(() -> {
            try {
                binding.checkAll.clearAnimation();
                binding.checkAll.setImageResource(R.drawable.ic_site_check);
                binding.checkAll.setEnabled(true);
            } catch (Throwable ignored) { com.fongmi.android.tv.utils.SilentCatch.on(ignored); }
            com.fongmi.android.tv.utils.Notify.show("自检完成 " + total + " 个站点，可用 " + ok + " 个");
        });
    }

    private void onBlockToggle(View view) {
        Util.hideKeyboard(binding.keyword);
        block = !block;
        binding.block.setSelected(block);
        binding.block.setImageResource(block ? R.drawable.ic_site_visible : R.drawable.ic_site_hidden);
        adapter.block(block);
        groups = getGroups();
        setGroupView();
        filter();
        binding.recycler.scrollToPosition(0);
    }

    private void onColumnToggle(View view) {
        Util.hideKeyboard(binding.keyword);
        int nextColumn = columnCount == 1 ? 2 : 1;
        Setting.putSiteColumn(nextColumn);
        setColumnCount(nextColumn);
    }

    private void setColumnCount(int count) {
        columnCount = count == 2 ? 2 : 1;
        if (itemDecoration != null) binding.recycler.removeItemDecoration(itemDecoration);
        itemDecoration = new SpaceItemDecoration(columnCount, 8);
        binding.recycler.addItemDecoration(itemDecoration);
        binding.recycler.setLayoutManager(columnCount == 1 ? new LinearLayoutManager(requireContext()) : new GridLayoutManager(requireContext(), columnCount));
        binding.search.setImageResource(columnCount == 1 ? R.drawable.ic_site_double_column : R.drawable.ic_site_single_column);
        if (adapter != null) adapter.column(columnCount);
    }

    private List<String> getGroups() {
        return new ArrayList<>(Site.getGroups(SiteBlockSetting.filter(VodConfig.get().getSites(), block)));
    }

    private void setGroupView() {
        if (groups.isEmpty()) {
            selectedGroup = "";
            binding.groupScroll.setVisibility(View.GONE);
            return;
        }
        if (!TextUtils.isEmpty(selectedGroup) && !groups.contains(selectedGroup)) selectedGroup = "";
        binding.groupScroll.setVisibility(View.VISIBLE);
        binding.groupList.removeAllViews();
        for (String group : groups) binding.groupList.addView(getGroupView(group));
        updateGroupView();
    }

    private MaterialButton getGroupView(String group) {
        MaterialButton button = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        LinearLayoutCompat.LayoutParams params = new LinearLayoutCompat.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMarginEnd(ResUtil.dp2px(8));
        button.setLayoutParams(params);
        // 显示去掉 [] 方括号，内部 group 标识保持 [xxx] 不变（inGroup 过滤依赖该格式）
        button.setText(group.startsWith("[") && group.endsWith("]") && group.length() > 2
                ? group.substring(1, group.length() - 1) : group);
        button.setSingleLine(true);
        button.setAllCaps(false);
        button.setMinWidth(0);
        button.setMinHeight(0);
        button.setMinimumWidth(0);
        button.setMinimumHeight(0);
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setPadding(ResUtil.dp2px(14), ResUtil.dp2px(6), ResUtil.dp2px(14), ResUtil.dp2px(6));
        button.setTextColor(ContextCompat.getColorStateList(requireContext(), R.color.site_group_text));
        button.setBackgroundTintList(ContextCompat.getColorStateList(requireContext(), R.color.dialog_outlined_button_bg));
        button.setStrokeColor(ContextCompat.getColorStateList(requireContext(), R.color.site_group_stroke));
        button.setOnClickListener(v -> onGroupClick(group, button));
        return button;
    }

    private void onGroupClick(String group, View view) {
        selectedGroup = group.equals(selectedGroup) ? "" : group;
        updateGroupView();
        filter();
        binding.recycler.scrollToPosition(0);
        if (!TextUtils.isEmpty(selectedGroup)) centerGroup(view);
    }

    private void updateGroupView() {
        for (int i = 0; i < binding.groupList.getChildCount(); i++) {
            View view = binding.groupList.getChildAt(i);
            boolean selected = ((MaterialButton) view).getText().toString().equals(selectedGroup);
            view.setSelected(selected);
            // 选中态已由强调色边框/文字表达，未选中项保持原色，不再降透明度
            view.setAlpha(1.0f);
        }
    }

    private void centerGroup(View view) {
        binding.groupScroll.post(() -> binding.groupScroll.smoothScrollTo(Math.max(0, view.getLeft() + view.getWidth() / 2 - binding.groupScroll.getWidth() / 2), 0));
    }

    private void filter() {
        adapter.filter(selectedGroup, binding.keyword.getText().toString());
    }

    @Override
    public void onTextClick(Site item) {
        if (block) {
            SiteBlockSetting.toggle(item);
            filter();
            return;
        }
        if (listener != null) listener.setSite(item);
        dismiss();
    }

    @Override
    public void onSearchClick(int position, Site item) {
        item.setSearchable(!item.isSearchable()).save();
        adapter.notifyItemChanged(position);
    }

    @Override
    public void onChangeClick(int position, Site item) {
        item.setChangeable(!item.isChangeable()).save();
        adapter.notifyItemChanged(position);
    }

    @Override
    public boolean onTextLongClick(SiteAdapter.ViewHolder holder) {
        if (sortTouchHelper == null || holder.getBindingAdapterPosition() == RecyclerView.NO_POSITION) return false;
        Util.hideKeyboard(binding.keyword);
        sortTouchHelper.startDrag(holder);
        return true;
    }

    @Override
    public boolean onSearchLongClick(Site item) {
        boolean result = !item.isSearchable();
        adapter.getItems().forEach(site -> site.setSearchable(result).save());
        adapter.notifyItemRangeChanged(0, adapter.getItemCount());
        return true;
    }

    @Override
    public boolean onChangeLongClick(Site item) {
        boolean result = !item.isChangeable();
        adapter.getItems().forEach(site -> site.setChangeable(result).save());
        adapter.notifyItemRangeChanged(0, adapter.getItemCount());
        return true;
    }

    @Override
    public void onStart() {
        super.onStart();
        if (adapter.getItemCount() == 0 && SiteBlockSetting.filter(VodConfig.get().getSites(), true).isEmpty()) dismiss();
        else configureWindow();
    }

    private void configureWindow() {
        if (getDialog() == null || getDialog().getWindow() == null) return;
        Window window = getDialog().getWindow();
        // 不要 setBackgroundDrawable(TRANSPARENT)：那会把 DialogThemeHelper 在 create()
        // 里套好的「当前弹窗风格边框背景」抹掉，导致站点弹窗永远白底紫边、不跟随风格。
        // 让窗口保留主题背景，只清 padding 即可。
        window.clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        if (window.getDecorView() != null) window.getDecorView().setPadding(0, 0, 0, 0);
        // 尺寸规则与源脚本弹窗、源码预览弹窗共用一处（DialogThemeHelper），
        // 保证这三个列表类弹窗同宽同高；改尺寸只改 applyListDialogSize。
        DialogThemeHelper.applyListDialogSize(window);
    }
}
