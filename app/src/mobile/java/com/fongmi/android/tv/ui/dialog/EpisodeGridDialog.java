package com.fongmi.android.tv.ui.dialog;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.viewbinding.ViewBinding;
import androidx.viewpager2.adapter.FragmentStateAdapter;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.databinding.DialogEpisodeGridBinding;
import com.fongmi.android.tv.ui.adapter.EpisodeAdapter;
import com.fongmi.android.tv.ui.fragment.EpisodeFragment;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.tabs.TabLayoutMediator;

import java.util.ArrayList;
import java.util.List;

public class EpisodeGridDialog extends BaseBottomSheetDialog {

    private final List<String> titles;
    private DialogEpisodeGridBinding binding;
    private List<Episode> episodes;
    private boolean reverse;
    private boolean shortDrama;
    private int spanCount;
    private int itemCount;

    public EpisodeGridDialog() {
        this.titles = new ArrayList<>();
        this.spanCount = 5;
    }

    public static EpisodeGridDialog create() {
        return new EpisodeGridDialog();
    }

    public EpisodeGridDialog reverse(boolean reverse) {
        this.reverse = reverse;
        return this;
    }

    public EpisodeGridDialog episodes(List<Episode> episodes) {
        this.episodes = episodes;
        return this;
    }

    /** 短剧模式：隐藏分页标签，全部集数一页滚动，弹窗只占半屏。 */
    public EpisodeGridDialog shortDrama(boolean shortDrama) {
        this.shortDrama = shortDrama;
        return this;
    }

    public void show(FragmentActivity activity) {
        for (Fragment f : activity.getSupportFragmentManager().getFragments()) if (f instanceof EpisodeGridDialog) return;
        show(activity.getSupportFragmentManager(), null);
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return binding = DialogEpisodeGridBinding.inflate(inflater, container, false);
    }

    @Override
    protected void initView() {
        setSpanCount();
        setTitles();
        setPager();
        if (shortDrama) {
            binding.tabs.setVisibility(android.view.View.GONE);
            ViewGroup.LayoutParams params = binding.pager.getLayoutParams();
            params.height = (int) (ResUtil.getScreenHeight(requireActivity()) * 0.45f);
            binding.pager.setLayoutParams(params);
        }
    }

    @Override
    protected void initEvent() {
        getChildFragmentManager().setFragmentResultListener("result", this, (requestKey, bundle) -> {
            ((EpisodeAdapter.OnClickListener) requireActivity()).onItemClick(bundle.getParcelable("episode"));
            dismiss();
        });
    }

    private void setSpanCount() {
        // Flexbox 自适应宽度：不再固定列数。这里只估算「每页放多少集」用于分页。
        // 胶囊宽度由文字决定，名越长一行放得越少 -> 每页集数相应减少。
        String longest = "";
        if (episodes != null) for (Episode e : episodes) {
            String n = e == null ? null : e.getDisplayName();
            if (n != null && n.length() > longest.length()) longest = n;
        }
        int chinese = 0, ascii = 0;
        for (int i = 0; i < longest.length(); i++) {
            if (longest.charAt(i) > 0x2E80) chinese++; else ascii++;
        }
        int chipNeedDp = chinese * 14 + ascii * 8 + 34;
        int screenDp = ResUtil.getScreenWidth() / Math.max(1, (int) requireActivity().getResources().getDisplayMetrics().density);
        int usableDp = screenDp - 24;
        int perRow = Math.max(1, usableDp / Math.max(60, chipNeedDp)); // 一行大约放几个
        int rows = ResUtil.isLand(requireActivity()) ? 5 : 10;          // 一页大约几行
        itemCount = Math.max(perRow * rows, 20);
        // 短剧模式全部一页，itemCount 由 setTitles 覆盖为 episodes.size()
    }

    private void setTitles() {
        if (shortDrama) {
            // 短剧不分页：一页装完全部集数，靠列表自身滚动
            itemCount = Math.max(1, episodes.size());
            titles.add(getString(R.string.detail_episode));
            return;
        }
        if (reverse) for (int i = episodes.size(); i > 0; i -= itemCount) titles.add(i + " - " + Math.max(i - itemCount - 1, 1));
        else for (int i = 0; i < episodes.size(); i += itemCount) titles.add((i + 1) + " - " + Math.min(i + itemCount, episodes.size()));
    }

    private void setPager() {
        binding.pager.setAdapter(new PageAdapter(this));
        new TabLayoutMediator(binding.tabs, binding.pager, (tab, position) -> tab.setText(titles.get(position))).attach();
        setCurrentPage();
    }

    private void setCurrentPage() {
        for (int i = 0; i < episodes.size(); i++) {
            if (episodes.get(i).isSelected()) {
                binding.pager.setCurrentItem(i / itemCount);
                break;
            }
        }
    }

    class PageAdapter extends FragmentStateAdapter {

        public PageAdapter(@NonNull Fragment fragment) {
            super(fragment);
        }

        @NonNull
        @Override
        public Fragment createFragment(int position) {
            return EpisodeFragment.newInstance(spanCount, episodes.subList(position * itemCount, Math.min(position * itemCount + itemCount, episodes.size())));
        }

        @Override
        public int getItemCount() {
            return titles.size();
        }
    }
}
